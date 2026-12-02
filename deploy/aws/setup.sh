#!/usr/bin/env bash
# One-shot AWS setup for ConnectionHub.
#
# Run it in AWS CloudShell (the browser terminal in the AWS console, already logged in):
#
#   git clone https://github.com/RanitBag/ConnectionHub.git
#   bash ConnectionHub/deploy/aws/setup.sh
#
# It creates, in the region selected in the console:
#   * an S3 bucket for uploaded images (publicly readable)
#   * an IAM role for the server (S3 upload, ECR pull, Systems Manager)
#   * an EC2 server (Amazon Linux 2023) with Docker installed, the repo cloned and a .env
#     with freshly generated passwords, plus a fixed public IP (Elastic IP)
#   * a firewall rule that opens port 8080 (the API gateway / Swagger UI)
#   * the GitHub -> AWS login (OIDC) and the role GitHub Actions uses to deploy
#
# Safe to run again: anything that already exists is reused.
# Server size: m7i-flex.large (2 vCPU, 8 GB) by default. It is allowed on AWS Free plan accounts,
# which restrict instance types. On a paid account you can choose another size, e.g.:
#   INSTANCE_TYPE=t3.xlarge bash setup.sh
set -euo pipefail

GITHUB_REPO="${GITHUB_REPO:-RanitBag/ConnectionHub}"
GIT_BRANCH="${GIT_BRANCH:-main}"
INSTANCE_TYPE="${INSTANCE_TYPE:-m7i-flex.large}"
NAME="connectionhub"
EC2_ROLE="${NAME}-ec2"
GH_ROLE="${NAME}-github-deploy"
SG_NAME="${NAME}-web"
OIDC_HOST="token.actions.githubusercontent.com"

step() { printf '\n\033[1;34m==> %s\033[0m\n' "$*"; }
ok()   { printf '    \033[32m✔\033[0m %s\n' "$*"; }
die()  { printf '\n\033[1;31mERROR: %s\033[0m\n' "$*" >&2; exit 1; }
is_none() { [[ -z "$1" || "$1" == "None" || "$1" == "null" ]]; }

command -v aws > /dev/null || die "The AWS CLI is not installed. Run this script in AWS CloudShell."

REGION="${AWS_REGION:-${AWS_DEFAULT_REGION:-$(aws configure get region 2> /dev/null || true)}}"
[[ -n "$REGION" ]] || die "No AWS region selected. Pick a region in the console (top right) and reopen CloudShell."
export AWS_DEFAULT_REGION="$REGION" AWS_PAGER=""

ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text) \
  || die "Could not reach AWS with your credentials."
BUCKET="${BUCKET:-${NAME}-uploads-${ACCOUNT_ID}}"

echo "Account: $ACCOUNT_ID   Region: $REGION   Server size: $INSTANCE_TYPE"
echo "GitHub repository: $GITHUB_REPO"

# --------------------------------------------------------------------------- S3
step "1/7  S3 bucket for uploaded images: $BUCKET"
if aws s3api head-bucket --bucket "$BUCKET" > /dev/null 2>&1; then
  ok "bucket already exists"
else
  if [[ "$REGION" == "us-east-1" ]]; then
    aws s3api create-bucket --bucket "$BUCKET" > /dev/null
  else
    aws s3api create-bucket --bucket "$BUCKET" \
      --create-bucket-configuration "LocationConstraint=$REGION" > /dev/null
  fi
  ok "bucket created"
fi
# Allow a public *bucket policy* (still blocks public ACLs), then let anyone read the images
aws s3api put-public-access-block --bucket "$BUCKET" --public-access-block-configuration \
  "BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=false,RestrictPublicBuckets=false"
if ! aws s3api put-bucket-policy --bucket "$BUCKET" --policy "{
    \"Version\": \"2012-10-17\",
    \"Statement\": [{
      \"Sid\": \"PublicReadUploads\",
      \"Effect\": \"Allow\",
      \"Principal\": \"*\",
      \"Action\": \"s3:GetObject\",
      \"Resource\": \"arn:aws:s3:::${BUCKET}/*\"
    }]
  }"; then
  die "Could not make the bucket public. In the S3 console, open 'Block Public Access settings for this account', untick 'Block public access to buckets and objects granted through new public bucket policies' and '...any public bucket policies', then run this script again."
fi
ok "images in the bucket are publicly readable"

# --------------------------------------------------------------------------- IAM: server role
step "2/7  IAM role for the server: $EC2_ROLE"
EC2_TRUST='{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"ec2.amazonaws.com"},"Action":"sts:AssumeRole"}]}'
if aws iam get-role --role-name "$EC2_ROLE" > /dev/null 2>&1; then
  ok "role already exists"
else
  aws iam create-role --role-name "$EC2_ROLE" --assume-role-policy-document "$EC2_TRUST" \
    --description "ConnectionHub server: S3 uploads, ECR pulls, Systems Manager" > /dev/null
  ok "role created"
fi
aws iam put-role-policy --role-name "$EC2_ROLE" --policy-name s3-upload --policy-document "{
  \"Version\": \"2012-10-17\",
  \"Statement\": [{\"Effect\": \"Allow\", \"Action\": \"s3:PutObject\", \"Resource\": \"arn:aws:s3:::${BUCKET}/*\"}]
}"
aws iam attach-role-policy --role-name "$EC2_ROLE" --policy-arn arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore
aws iam attach-role-policy --role-name "$EC2_ROLE" --policy-arn arn:aws:iam::aws:policy/AmazonEC2ContainerRegistryReadOnly
ok "permissions: upload to $BUCKET, pull images from ECR, managed by Systems Manager"

if ! aws iam get-instance-profile --instance-profile-name "$EC2_ROLE" > /dev/null 2>&1; then
  aws iam create-instance-profile --instance-profile-name "$EC2_ROLE" > /dev/null
fi
if [[ "$(aws iam get-instance-profile --instance-profile-name "$EC2_ROLE" --query 'length(InstanceProfile.Roles)' --output text)" == "0" ]]; then
  aws iam add-role-to-instance-profile --instance-profile-name "$EC2_ROLE" --role-name "$EC2_ROLE"
fi
ok "instance profile ready"

# --------------------------------------------------------------------------- Firewall
step "3/7  Firewall (security group): $SG_NAME"
VPC_ID=$(aws ec2 describe-vpcs --filters Name=is-default,Values=true --query 'Vpcs[0].VpcId' --output text)
is_none "$VPC_ID" && die "This region has no default VPC. Create one in the VPC console (Actions -> Create default VPC) and run again."
SG_ID=$(aws ec2 describe-security-groups --filters "Name=group-name,Values=$SG_NAME" "Name=vpc-id,Values=$VPC_ID" \
  --query 'SecurityGroups[0].GroupId' --output text)
if is_none "$SG_ID"; then
  SG_ID=$(aws ec2 create-security-group --group-name "$SG_NAME" --vpc-id "$VPC_ID" \
    --description "ConnectionHub: API gateway on port 8080" --query GroupId --output text)
  aws ec2 authorize-security-group-ingress --group-id "$SG_ID" --protocol tcp --port 8080 --cidr 0.0.0.0/0 > /dev/null
  ok "created; port 8080 open (no SSH port: use Session Manager in the browser instead)"
else
  ok "already exists"
fi

# --------------------------------------------------------------------------- EC2
step "4/7  EC2 server ($INSTANCE_TYPE, Amazon Linux 2023)"
INSTANCE_ID=$(aws ec2 describe-instances \
  --filters "Name=tag:Name,Values=$NAME" "Name=instance-state-name,Values=pending,running,stopping,stopped" \
  --query 'Reservations[0].Instances[0].InstanceId' --output text)

if is_none "$INSTANCE_ID"; then
  AMI_ID=$(aws ssm get-parameter --name /aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64 \
    --query Parameter.Value --output text)

  USER_DATA=$(mktemp)
  cat > "$USER_DATA" << EOF
#!/bin/bash
# First-boot setup for the ConnectionHub server (log: /var/log/connectionhub-setup.log)
set -euxo pipefail
exec > >(tee -a /var/log/connectionhub-setup.log) 2>&1

dnf install -y docker git
systemctl enable --now docker
usermod -aG docker ec2-user

mkdir -p /usr/local/lib/docker/cli-plugins
curl -fsSL --retry 5 https://github.com/docker/compose/releases/latest/download/docker-compose-linux-x86_64 \
  -o /usr/local/lib/docker/cli-plugins/docker-compose
chmod +x /usr/local/lib/docker/cli-plugins/docker-compose

# 4 GB swap as a safety net for memory spikes
if [ ! -f /swapfile ]; then
  fallocate -l 4G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

APP=/home/ec2-user/ConnectionHub
if [ ! -d "\$APP/.git" ]; then
  runuser -u ec2-user -- git clone --branch '$GIT_BRANCH' 'https://github.com/$GITHUB_REPO.git' "\$APP"
fi
if [ ! -f "\$APP/.env" ]; then
  cp "\$APP/.env.example" "\$APP/.env"
  sed -i \
    -e "s|^JWT_SECRET_KEY=.*|JWT_SECRET_KEY=\$(openssl rand -hex 32)|" \
    -e "s|^POSTGRES_PASSWORD=.*|POSTGRES_PASSWORD=\$(openssl rand -hex 16)|" \
    -e "s|^NEO4J_PASSWORD=.*|NEO4J_PASSWORD=\$(openssl rand -hex 16)|" \
    -e "s|^AWS_REGION=.*|AWS_REGION=$REGION|" \
    -e "s|^AWS_S3_BUCKET_NAME=.*|AWS_S3_BUCKET_NAME=$BUCKET|" \
    "\$APP/.env"
  chown ec2-user:ec2-user "\$APP/.env"
  chmod 600 "\$APP/.env"
fi
touch /var/lib/connectionhub-setup-done
echo "ConnectionHub server setup finished"
EOF

  echo "    waiting for the new IAM role to become usable..."
  aws iam wait instance-profile-exists --instance-profile-name "$EC2_ROLE"
  for attempt in 1 2 3 4 5 6 7 8; do
    if INSTANCE_ID=$(aws ec2 run-instances \
        --image-id "$AMI_ID" \
        --instance-type "$INSTANCE_TYPE" \
        --iam-instance-profile "Name=$EC2_ROLE" \
        --security-group-ids "$SG_ID" \
        --metadata-options "HttpTokens=required,HttpPutResponseHopLimit=2,HttpEndpoint=enabled" \
        --block-device-mappings 'DeviceName=/dev/xvda,Ebs={VolumeSize=30,VolumeType=gp3}' \
        --user-data "file://$USER_DATA" \
        --tag-specifications "ResourceType=instance,Tags=[{Key=Name,Value=$NAME}]" \
                             "ResourceType=volume,Tags=[{Key=Name,Value=$NAME}]" \
        --query 'Instances[0].InstanceId' --output text 2> "$USER_DATA.err"); then
      break
    fi
    if grep -q "Invalid IAM Instance Profile" "$USER_DATA.err" && (( attempt < 8 )); then
      sleep 10   # IAM changes take a few seconds to reach EC2
      continue
    fi
    cat "$USER_DATA.err" >&2
    die "Could not start the server."
  done
  rm -f "$USER_DATA" "$USER_DATA.err"
  ok "server $INSTANCE_ID launched"
else
  STATE=$(aws ec2 describe-instances --instance-ids "$INSTANCE_ID" --query 'Reservations[0].Instances[0].State.Name' --output text)
  ok "server $INSTANCE_ID already exists ($STATE)"
  if [[ "$STATE" == "stopped" ]]; then
    aws ec2 start-instances --instance-ids "$INSTANCE_ID" > /dev/null
    ok "starting it"
  fi
fi
echo "    waiting for the server to be running..."
aws ec2 wait instance-running --instance-ids "$INSTANCE_ID"
ok "running"

# --------------------------------------------------------------------------- Elastic IP
step "5/7  Fixed public IP address (Elastic IP)"
ALLOC_ID=$(aws ec2 describe-addresses --filters "Name=tag:Name,Values=$NAME" --query 'Addresses[0].AllocationId' --output text)
if is_none "$ALLOC_ID"; then
  ALLOC_ID=$(aws ec2 allocate-address --domain vpc \
    --tag-specifications "ResourceType=elastic-ip,Tags=[{Key=Name,Value=$NAME}]" --query AllocationId --output text)
fi
aws ec2 associate-address --instance-id "$INSTANCE_ID" --allocation-id "$ALLOC_ID" --allow-reassociation > /dev/null
PUBLIC_IP=$(aws ec2 describe-addresses --allocation-ids "$ALLOC_ID" --query 'Addresses[0].PublicIp' --output text)
ok "public IP: $PUBLIC_IP"

# --------------------------------------------------------------------------- GitHub OIDC + deploy role
step "6/7  Let GitHub Actions deploy (OIDC login + role $GH_ROLE)"
OIDC_ARN="arn:aws:iam::${ACCOUNT_ID}:oidc-provider/${OIDC_HOST}"
if aws iam get-open-id-connect-provider --open-id-connect-provider-arn "$OIDC_ARN" > /dev/null 2>&1; then
  ok "GitHub login provider already exists"
else
  aws iam create-open-id-connect-provider --url "https://$OIDC_HOST" --client-id-list sts.amazonaws.com \
    --thumbprint-list 6938fd4d98bab03faadb97b34396831e3780aea1 > /dev/null
  ok "GitHub login provider created"
fi

GH_TRUST="{
  \"Version\": \"2012-10-17\",
  \"Statement\": [{
    \"Effect\": \"Allow\",
    \"Principal\": {\"Federated\": \"$OIDC_ARN\"},
    \"Action\": \"sts:AssumeRoleWithWebIdentity\",
    \"Condition\": {
      \"StringEquals\": {
        \"${OIDC_HOST}:aud\": \"sts.amazonaws.com\",
        \"${OIDC_HOST}:sub\": [
          \"repo:${GITHUB_REPO}:ref:refs/heads/main\",
          \"repo:${GITHUB_REPO}:environment:production\"
        ]
      }
    }
  }]
}"
if aws iam get-role --role-name "$GH_ROLE" > /dev/null 2>&1; then
  aws iam update-assume-role-policy --role-name "$GH_ROLE" --policy-document "$GH_TRUST"
  ok "deploy role already exists (trust policy refreshed)"
else
  aws iam create-role --role-name "$GH_ROLE" --assume-role-policy-document "$GH_TRUST" \
    --description "GitHub Actions for $GITHUB_REPO: push images to ECR, deploy via SSM" > /dev/null
  ok "deploy role created"
fi
aws iam put-role-policy --role-name "$GH_ROLE" --policy-name deploy --policy-document "{
  \"Version\": \"2012-10-17\",
  \"Statement\": [
    {\"Sid\": \"EcrLogin\", \"Effect\": \"Allow\", \"Action\": \"ecr:GetAuthorizationToken\", \"Resource\": \"*\"},
    {\"Sid\": \"EcrPush\", \"Effect\": \"Allow\", \"Action\": [
        \"ecr:DescribeRepositories\", \"ecr:CreateRepository\", \"ecr:PutLifecyclePolicy\",
        \"ecr:BatchCheckLayerAvailability\", \"ecr:BatchGetImage\", \"ecr:GetDownloadUrlForLayer\",
        \"ecr:InitiateLayerUpload\", \"ecr:UploadLayerPart\", \"ecr:CompleteLayerUpload\", \"ecr:PutImage\"],
      \"Resource\": \"arn:aws:ecr:${REGION}:${ACCOUNT_ID}:repository/${NAME}/*\"},
    {\"Sid\": \"DeployViaSsm\", \"Effect\": \"Allow\", \"Action\": \"ssm:SendCommand\", \"Resource\": [
        \"arn:aws:ec2:${REGION}:${ACCOUNT_ID}:instance/${INSTANCE_ID}\",
        \"arn:aws:ssm:${REGION}::document/AWS-RunShellScript\"]},
    {\"Sid\": \"ReadDeployResult\", \"Effect\": \"Allow\", \"Action\": \"ssm:GetCommandInvocation\", \"Resource\": \"*\"}
  ]
}"
GH_ROLE_ARN=$(aws iam get-role --role-name "$GH_ROLE" --query Role.Arn --output text)
ok "GitHub may push images and deploy to $INSTANCE_ID only"

# --------------------------------------------------------------------------- Wait for the server
step "7/7  Waiting for the server to finish installing (about 2-4 minutes)"
SSM_STATUS=""
for _ in $(seq 1 36); do
  SSM_STATUS=$(aws ssm describe-instance-information --filters "Key=InstanceIds,Values=$INSTANCE_ID" \
    --query 'InstanceInformationList[0].PingStatus' --output text 2> /dev/null || true)
  [[ "$SSM_STATUS" == "Online" ]] && break
  sleep 10
done
if [[ "$SSM_STATUS" == "Online" ]]; then
  ok "server is online in Systems Manager"
else
  echo "    The server is not reporting to Systems Manager yet. Give it a few more minutes before deploying."
fi

cat << EOF

$(printf '\033[1;32m')All AWS resources are ready.$(printf '\033[0m')

Add these 3 variables in GitHub
  (repository -> Settings -> Secrets and variables -> Actions -> Variables tab -> New repository variable):

    AWS_ROLE_ARN      $GH_ROLE_ARN
    AWS_REGION        $REGION
    EC2_INSTANCE_ID   $INSTANCE_ID

Then: Settings -> Environments -> New environment named  production
Then: Actions tab -> CI/CD -> Run workflow (branch: main)

When the run is green, open Swagger UI:

    http://$PUBLIC_IP:8080/swagger-ui.html

Uploaded images go to the S3 bucket: $BUCKET
EOF
