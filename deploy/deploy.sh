#!/usr/bin/env bash
# Pull a given image tag from ECR and (re)start the stack. Runs on the EC2 host.
# The GitHub Actions "deploy" job calls this through AWS Systems Manager, but it can
# also be run by hand:
#
#   IMAGE_REGISTRY=<account>.dkr.ecr.<region>.amazonaws.com/connectionhub \
#   IMAGE_TAG=<git-sha> AWS_REGION=<region> bash deploy/deploy.sh
set -euo pipefail

: "${IMAGE_REGISTRY:?IMAGE_REGISTRY is required}"
: "${IMAGE_TAG:?IMAGE_TAG is required}"
AWS_REGION="${AWS_REGION:-ap-south-1}"
EXPECTED_APPS=6          # services that must register with Eureka
WAIT_SECONDS=300

cd "$(dirname "$0")/.."

if [[ ! -f .env ]]; then
  echo "ERROR: $(pwd)/.env not found. Create it from .env.example first (see DEPLOYMENT.md)." >&2
  exit 1
fi

echo "==> Logging in to ${IMAGE_REGISTRY%%/*}"
aws ecr get-login-password --region "$AWS_REGION" \
  | docker login --username AWS --password-stdin "${IMAGE_REGISTRY%%/*}"

# Shell variables take precedence over the values in .env
export IMAGE_REGISTRY IMAGE_TAG

echo "==> Pulling images for tag $IMAGE_TAG"
docker compose pull --quiet

echo "==> Starting stack"
docker compose up -d --no-build --remove-orphans

echo "==> Waiting for $EXPECTED_APPS services to register with Eureka (up to ${WAIT_SECONDS}s)"
deadline=$((SECONDS + WAIT_SECONDS))
registered=0
while (( SECONDS < deadline )); do
  registered=$(docker compose exec -T discovery-server \
      curl -fsS -H 'Accept: application/json' http://localhost:8761/eureka/apps 2>/dev/null \
    | grep -o '"status":"UP"' | wc -l || true)
  if (( registered >= EXPECTED_APPS )); then
    break
  fi
  sleep 10
done

docker compose ps --format 'table {{.Service}}\t{{.Image}}\t{{.Status}}'

if (( registered < EXPECTED_APPS )); then
  echo "ERROR: only $registered/$EXPECTED_APPS services are UP in Eureka after ${WAIT_SECONDS}s." >&2
  echo "Recent logs:" >&2
  docker compose logs --tail 30 >&2 || true
  exit 1
fi

echo "==> All $registered services are UP"

# Remove images no container uses that are older than a week (keeps recent rollback targets)
docker image prune -af --filter "until=168h" > /dev/null || true

echo "==> Deployed $IMAGE_TAG"
