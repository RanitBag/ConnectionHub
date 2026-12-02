#!/usr/bin/env bash
# Delete everything deploy/aws/setup.sh created, so nothing keeps costing money.
# Run in AWS CloudShell, in the same region you used for setup:
#
#   bash ConnectionHub/deploy/aws/teardown.sh
#
# WARNING: this permanently deletes the server, its databases and every uploaded image.
set -uo pipefail

NAME="connectionhub"
EC2_ROLE="${NAME}-ec2"
GH_ROLE="${NAME}-github-deploy"
SG_NAME="${NAME}-web"

step() { printf '\n\033[1;34m==> %s\033[0m\n' "$*"; }
ok()   { printf '    \033[32m✔\033[0m %s\n' "$*"; }
is_none() { [[ -z "$1" || "$1" == "None" || "$1" == "null" ]]; }

REGION="${AWS_REGION:-${AWS_DEFAULT_REGION:-$(aws configure get region 2> /dev/null || true)}}"
[[ -n "$REGION" ]] || { echo "No AWS region selected." >&2; exit 1; }
export AWS_DEFAULT_REGION="$REGION" AWS_PAGER=""
ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text) || exit 1
BUCKET="${BUCKET:-${NAME}-uploads-${ACCOUNT_ID}}"

cat << EOF
This will PERMANENTLY delete, in account $ACCOUNT_ID / region $REGION:
  - the ConnectionHub EC2 server and its disk (all database data)
  - its Elastic IP and security group
  - the S3 bucket $BUCKET and every image in it
  - the ECR image repositories under $NAME/
  - the IAM roles $EC2_ROLE and $GH_ROLE
EOF
read -r -p "Type  delete  to continue: " answer
[[ "$answer" == "delete" ]] || { echo "Cancelled, nothing was deleted."; exit 0; }

step "EC2 server"
INSTANCE_IDS=$(aws ec2 describe-instances \
  --filters "Name=tag:Name,Values=$NAME" "Name=instance-state-name,Values=pending,running,stopping,stopped" \
  --query 'Reservations[].Instances[].InstanceId' --output text)
if ! is_none "$INSTANCE_IDS"; then
  # shellcheck disable=SC2086
  aws ec2 terminate-instances --instance-ids $INSTANCE_IDS > /dev/null
  echo "    waiting for the server to shut down (1-2 minutes)..."
  # shellcheck disable=SC2086
  aws ec2 wait instance-terminated --instance-ids $INSTANCE_IDS
  ok "terminated $INSTANCE_IDS"
else
  ok "none found"
fi

step "Elastic IP"
for alloc in $(aws ec2 describe-addresses --filters "Name=tag:Name,Values=$NAME" --query 'Addresses[].AllocationId' --output text); do
  aws ec2 release-address --allocation-id "$alloc" && ok "released $alloc"
done

step "Security group"
SG_ID=$(aws ec2 describe-security-groups --filters "Name=group-name,Values=$SG_NAME" --query 'SecurityGroups[0].GroupId' --output text 2> /dev/null)
if ! is_none "$SG_ID"; then
  aws ec2 delete-security-group --group-id "$SG_ID" && ok "deleted $SG_ID"
else
  ok "none found"
fi

step "S3 bucket"
if aws s3api head-bucket --bucket "$BUCKET" > /dev/null 2>&1; then
  aws s3 rb "s3://$BUCKET" --force > /dev/null && ok "deleted $BUCKET"
else
  ok "none found"
fi

step "ECR image repositories"
for repo in $(aws ecr describe-repositories --query "repositories[?starts_with(repositoryName, '${NAME}/')].repositoryName" --output text 2> /dev/null); do
  aws ecr delete-repository --repository-name "$repo" --force > /dev/null && ok "deleted $repo"
done

step "IAM roles"
delete_role() {
  local role=$1
  aws iam get-role --role-name "$role" > /dev/null 2>&1 || { ok "$role not found"; return; }
  for arn in $(aws iam list-attached-role-policies --role-name "$role" --query 'AttachedPolicies[].PolicyArn' --output text); do
    aws iam detach-role-policy --role-name "$role" --policy-arn "$arn"
  done
  for policy in $(aws iam list-role-policies --role-name "$role" --query 'PolicyNames[]' --output text); do
    aws iam delete-role-policy --role-name "$role" --policy-name "$policy"
  done
  for profile in $(aws iam list-instance-profiles-for-role --role-name "$role" --query 'InstanceProfiles[].InstanceProfileName' --output text); do
    aws iam remove-role-from-instance-profile --instance-profile-name "$profile" --role-name "$role"
    aws iam delete-instance-profile --instance-profile-name "$profile"
  done
  aws iam delete-role --role-name "$role" && ok "deleted $role"
}
delete_role "$EC2_ROLE"
delete_role "$GH_ROLE"

cat << EOF

Done. The GitHub login provider (token.actions.githubusercontent.com) under IAM -> Identity providers
was kept: it costs nothing and other projects may use it. Delete it there if you no longer need it.
Also remove the AWS_* variables in GitHub so the pipeline stops trying to deploy.
EOF
