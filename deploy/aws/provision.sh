#!/usr/bin/env bash
# Creates the AWS resources of ashdod-bonded. Safe to run again: existing resources are kept.
# Shared with the other apps: cluster "mnjlabs", load balancer "mnjlabs-alb", database server "bearing-pg".
# It never changes a resource of sclad. Next steps: dbcopy.sh, deploy.sh, then domain.sh once the DNS records exist.
set -euo pipefail
export AWS_PAGER="" MSYS_NO_PATHCONV=1 AWS_DEFAULT_REGION=us-east-1
APP=ashdod-bonded; DOMAIN=ashdodbonded.mnjlabs.com; ACCOUNT=876762733422
VPC=vpc-0cfdf13e953aff54e
HTTPS_LISTENER=arn:aws:elasticloadbalancing:us-east-1:$ACCOUNT:listener/app/mnjlabs-alb/8b04ddde8fa53d12/5610aa0865cd0abd

aws ecr describe-repositories --repository-names mnjlabs/$APP >/dev/null 2>&1 \
  || aws ecr create-repository --repository-name mnjlabs/$APP --image-scanning-configuration scanOnPush=true >/dev/null
aws logs create-log-group --log-group-name /ecs/$APP 2>/dev/null || true
aws logs put-retention-policy --log-group-name /ecs/$APP --retention-in-days 30
for s in db-password admin-password; do
  aws secretsmanager describe-secret --secret-id $APP/$s >/dev/null 2>&1 \
    || aws secretsmanager create-secret --name $APP/$s --secret-string "$(openssl rand -hex 20)" >/dev/null
done
echo "ok: image store, logs, secrets"

TRUST='{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"ecs-tasks.amazonaws.com"},"Action":"sts:AssumeRole","Condition":{"StringEquals":{"aws:SourceAccount":"'$ACCOUNT'"},"ArnLike":{"aws:SourceArn":"arn:aws:ecs:us-east-1:'$ACCOUNT':*"}}}]}'
role() { aws iam get-role --role-name "$1" >/dev/null 2>&1 || aws iam create-role --role-name "$1" --assume-role-policy-document "$TRUST" >/dev/null; }
secrets_policy() {  # role, resources as JSON list
  aws iam attach-role-policy --role-name "$1" --policy-arn arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy
  aws iam put-role-policy --role-name "$1" --policy-name secrets-read --policy-document \
    '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Action":"secretsmanager:GetSecretValue","Resource":'"$2"'}]}'
}
S=arn:aws:secretsmanager:us-east-1:$ACCOUNT:secret
role $APP-exec-role;   secrets_policy $APP-exec-role "[\"$S:$APP/*\"]"                       # the app: own secrets only
role $APP-dbcopy-role; secrets_policy $APP-dbcopy-role "[\"$S:$APP/*\",\"$S:bearing/db-password-PLpN8Z\",\"$S:sclad/db-password-Ar6bPs\"]"   # the copy job
role $APP-task-role
aws iam put-role-policy --role-name $APP-task-role --policy-name ses-send-tally --policy-document \
  '{"Version":"2012-10-17","Statement":[{"Sid":"SendTallyReports","Effect":"Allow","Action":["ses:SendEmail","ses:SendRawEmail"],"Resource":"arn:aws:ses:us-east-1:'$ACCOUNT':identity/'$DOMAIN'","Condition":{"StringEquals":{"ses:FromAddress":"tally@'$DOMAIN'"}}}]}'
echo "ok: roles"

aws sesv2 get-email-identity --email-identity $DOMAIN >/dev/null 2>&1 || aws sesv2 create-email-identity --email-identity $DOMAIN >/dev/null
CERT=$(aws acm list-certificates --query "CertificateSummaryList[?DomainName=='$DOMAIN'].CertificateArn|[0]" --output text)
[ "$CERT" != None ] || { CERT=$(aws acm request-certificate --domain-name $DOMAIN --validation-method DNS --query CertificateArn --output text); sleep 10; }

TG=$(aws elbv2 describe-target-groups --names $APP-tg --query 'TargetGroups[0].TargetGroupArn' --output text 2>/dev/null) \
  || TG=$(aws elbv2 create-target-group --name $APP-tg --protocol HTTP --port 8080 --vpc-id $VPC --target-type ip \
       --health-check-path /actuator/health/readiness --healthy-threshold-count 2 --unhealthy-threshold-count 3 \
       --query 'TargetGroups[0].TargetGroupArn' --output text)
aws elbv2 modify-target-group-attributes --target-group-arn "$TG" --attributes Key=deregistration_delay.timeout_seconds,Value=30 >/dev/null
aws elbv2 describe-rules --listener-arn $HTTPS_LISTENER --output text | grep -q "$DOMAIN" \
  || aws elbv2 create-rule --listener-arn $HTTPS_LISTENER --priority 18 --conditions Field=host-header,Values=$DOMAIN \
       --actions Type=forward,TargetGroupArn="$TG" >/dev/null
echo "ok: e-mail identity, certificate, load balancer rule"

echo "== DNS records to add at Squarespace (CNAME, host without .mnjlabs.com)"
host() { echo "${1%.}" | sed 's/\.mnjlabs\.com$//'; }
echo "$(host $DOMAIN)  ->  $(aws elbv2 describe-load-balancers --names mnjlabs-alb --query 'LoadBalancers[0].DNSName' --output text)"
read -r N V < <(aws acm describe-certificate --certificate-arn "$CERT" --query 'Certificate.DomainValidationOptions[0].ResourceRecord.[Name,Value]' --output text)
V=$(tr -d "\r" <<<"$V"); echo "$(host "$N")  ->  ${V%.}"
for t in $(aws sesv2 get-email-identity --email-identity $DOMAIN --query 'DkimAttributes.Tokens[]' --output text); do
  echo "$(host $t._domainkey.$DOMAIN)  ->  $t.dkim.amazonses.com"
done

# http://  ->  https://
HTTP_LISTENER=arn:aws:elasticloadbalancing:us-east-1:$ACCOUNT:listener/app/mnjlabs-alb/8b04ddde8fa53d12/e8ef4f9e03ca34f6
aws elbv2 describe-rules --listener-arn $HTTP_LISTENER --output text | grep -q "$DOMAIN" \
  || aws elbv2 create-rule --listener-arn $HTTP_LISTENER --priority 18 --conditions Field=host-header,Values=$DOMAIN \
       --actions 'Type=redirect,RedirectConfig={Protocol=HTTPS,Port=443,StatusCode=HTTP_301}' >/dev/null
