#!/usr/bin/env bash
# Creates the database "ashdod_bonded" and fills it with a copy of the live sclad data (sclad is only read).
# Usage: deploy/aws/dbcopy.sh            first copy; stops when the database already has data
#        RESET=yes deploy/aws/dbcopy.sh  DELETES all data of ashdod_bonded and copies sclad again
set -euo pipefail
export AWS_PAGER="" MSYS_NO_PATHCONV=1 AWS_DEFAULT_REGION=us-east-1
cd "$(dirname "$0")"
RESET=${RESET:-no} python - <<'PY'
import json, os
s = 'arn:aws:secretsmanager:us-east-1:876762733422:secret:'
role = 'arn:aws:iam::876762733422:role/ashdod-bonded-dbcopy-role'
json.dump({
  'family': 'ashdod-bonded-dbcopy', 'networkMode': 'awsvpc', 'requiresCompatibilities': ['FARGATE'], 'cpu': '256', 'memory': '512',
  'executionRoleArn': role,
  'containerDefinitions': [{
    'name': 'dbcopy', 'image': 'public.ecr.aws/docker/library/postgres:18-alpine', 'essential': True,
    'entryPoint': ['sh', '-c'], 'command': [open('dbcopy.sql.sh', encoding='utf-8').read()],
    'environment': [{'name': 'PGHOST', 'value': 'bearing-pg.ccn2momooqg6.us-east-1.rds.amazonaws.com'},
                    {'name': 'PGSSLMODE', 'value': 'require'}, {'name': 'RESET', 'value': os.environ['RESET']}],
    'secrets': [{'name': 'ADMIN_PW', 'valueFrom': s + 'bearing/db-password-PLpN8Z'},
                {'name': 'SOURCE_PW', 'valueFrom': s + 'sclad/db-password-Ar6bPs'},
                {'name': 'APP_PW', 'valueFrom': s + 'ashdod-bonded/db-password'}],
    'logConfiguration': {'logDriver': 'awslogs', 'options': {'awslogs-group': '/ecs/ashdod-bonded',
                         'awslogs-region': 'us-east-1', 'awslogs-stream-prefix': 'dbcopy'}}}]},
  open('dbcopy-task.json', 'w'), indent=2)
PY
aws ecs register-task-definition --cli-input-json file://dbcopy-task.json >/dev/null; rm dbcopy-task.json
TASK=$(aws ecs run-task --cluster mnjlabs --launch-type FARGATE --task-definition ashdod-bonded-dbcopy \
  --network-configuration 'awsvpcConfiguration={subnets=[subnet-0bc66ed244849c9c7,subnet-03d160f36d82a734c],securityGroups=[sg-0b2b2b4ce14915a21],assignPublicIp=ENABLED}' \
  --query 'tasks[0].taskArn' --output text | tr -d '\r')
aws ecs wait tasks-stopped --cluster mnjlabs --tasks "$TASK"
aws logs get-log-events --log-group-name /ecs/ashdod-bonded --log-stream-name "dbcopy/dbcopy/${TASK##*/}" --query 'events[].message' --output text | tr '\t' '\n' || true
CODE=$(aws ecs describe-tasks --cluster mnjlabs --tasks "$TASK" --query 'tasks[0].[containers[0].exitCode,stoppedReason]' --output text | tr -d '\r')
echo "exit: $CODE"; [ "${CODE%%[!0-9]*}" = 0 ]
