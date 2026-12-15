#!/usr/bin/env bash
# Release a new version of ashdod-bonded to AWS (ECS Fargate, cluster "mnjlabs", us-east-1).
#   1. builds the jar and pushes the image to ECR with Jib (no Docker needed)
#   2. registers a new task-definition revision pointing at that image
#   3. rolls the ECS service (circuit breaker rolls back automatically if the new tasks fail)
# Usage: deploy/aws/deploy.sh            (run from the project root, AWS CLI logged in)
set -euo pipefail
# Git Bash on Windows: MSYS_NO_PATHCONV=1 keeps "/ecs/..." intact for the AWS CLI, but it breaks Maven's
# launcher, so it is set per AWS command below and never exported.
aws() { MSYS_NO_PATHCONV=1 command aws "$@"; }

REGION=us-east-1
ACCOUNT=876762733422
REPO=$ACCOUNT.dkr.ecr.$REGION.amazonaws.com/mnjlabs/ashdod-bonded
TAG=$(date +%Y%m%d-%H%M)

# The React frontend is a project of its own; its build is written into src/main/resources/static.
WEB=../ashdod-bonded-web
if [ -d "$WEB" ]; then
  echo ">> frontend"
  (cd "$WEB" && npm ci --no-fund --no-audit && npm run build)
fi

echo ">> tests + image $REPO:$TAG"
mvn -B -q verify
mvn -B -q jib:build -Dimage="$REPO:$TAG" -Djib.to.tags=latest \
    -Djib.to.auth.username=AWS "-Djib.to.auth.password=$(aws ecr get-login-password --region $REGION)"

echo ">> task definition"
python - "$REPO:$TAG" <<'PY'
import json, sys
p = 'deploy/aws/task-definition.json'
td = json.load(open(p, encoding='utf-8'))
td['containerDefinitions'][0]['image'] = sys.argv[1]
json.dump(td, open(p, 'w', encoding='utf-8'), indent=2)  # ASCII (\u escapes): the AWS CLI on Windows cannot read UTF-8 files
PY
REV=$(aws ecs register-task-definition --cli-input-json file://deploy/aws/task-definition.json \
      --region $REGION --query "taskDefinition.taskDefinitionArn" --output text)

echo ">> rolling service to $REV"
if [ "$(aws ecs describe-services --cluster mnjlabs --services ashdod-bonded --region $REGION --query "services[?status=='ACTIVE']|length(@)" --output text | tr -d '\r')" = 0 ]; then
  TG=$(aws elbv2 describe-target-groups --names ashdod-bonded-tg --region $REGION --query 'TargetGroups[0].TargetGroupArn' --output text | tr -d '\r')
  aws ecs create-service --cluster mnjlabs --service-name ashdod-bonded --task-definition "$REV" --desired-count 1 --launch-type FARGATE --region $REGION \
      --network-configuration 'awsvpcConfiguration={subnets=[subnet-0bc66ed244849c9c7,subnet-03d160f36d82a734c],securityGroups=[sg-0b2b2b4ce14915a21],assignPublicIp=ENABLED}' \
      --load-balancers "targetGroupArn=$TG,containerName=ashdod-bonded,containerPort=8080" --health-check-grace-period-seconds 240 \
      --deployment-configuration 'deploymentCircuitBreaker={enable=true,rollback=true},maximumPercent=200,minimumHealthyPercent=100' \
      --query "service.status" --output text
else
  aws ecs update-service --cluster mnjlabs --service ashdod-bonded --task-definition "$REV" --region $REGION \
      --query "service.deployments[0].rolloutState" --output text
fi
aws ecs wait services-stable --cluster mnjlabs --services ashdod-bonded --region $REGION
echo ">> done: https://ashdodbonded.mnjlabs.com"
