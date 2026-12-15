#!/usr/bin/env bash
# Run once after the DNS records exist: attaches the certificate to the load balancer and shows the e-mail status.
set -euo pipefail
export AWS_PAGER="" MSYS_NO_PATHCONV=1 AWS_DEFAULT_REGION=us-east-1
D=ashdodbonded.mnjlabs.com
CERT=$(aws acm list-certificates --certificate-statuses ISSUED --query "CertificateSummaryList[?DomainName=='$D'].CertificateArn|[0]" --output text | tr -d '\r')
echo "e-mail verified: $(aws sesv2 get-email-identity --email-identity $D --query VerifiedForSendingStatus --output text)"
[ "$CERT" != None ] || { echo "certificate: not issued yet, DNS records missing or not visible yet"; exit 1; }
aws elbv2 add-listener-certificates --certificates CertificateArn="$CERT" \
  --listener-arn arn:aws:elasticloadbalancing:us-east-1:876762733422:listener/app/mnjlabs-alb/8b04ddde8fa53d12/5610aa0865cd0abd >/dev/null
echo "certificate attached: https://$D"
