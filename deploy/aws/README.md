# ashdod-bonded on AWS

Zero point: an exact copy of [sclad](https://sclad.mnjlabs.com) (commit `73c8427`, build v17). sclad itself must stay untouched.

| Resource | Name |
|---|---|
| Region / cluster | us-east-1, ECS cluster `mnjlabs` (shared) |
| Service, task family | `ashdod-bonded` (Fargate 0.5 vCPU / 1 GB) |
| Image | ECR `mnjlabs/ashdod-bonded` |
| Load balancer | shared `mnjlabs-alb`, rule priority 18, target group `ashdod-bonded-tg` |
| Database | `ashdod_bonded` + own user on the shared RDS server `bearing-pg` |
| Secrets | `ashdod-bonded/db-password`, `ashdod-bonded/admin-password` |
| Roles | `ashdod-bonded-exec-role` (reads only its own secrets), `ashdod-bonded-task-role` (e-mail), `ashdod-bonded-dbcopy-role` (copy job) |
| E-mail | SES identity `ashdodbonded.mnjlabs.com`, sender `tally@ashdodbonded.mnjlabs.com` |
| Logs | CloudWatch `/ecs/ashdod-bonded` (30 days) |

sclad's extra CloudFront and API Gateway addresses were not copied: they were a workaround until its DNS worked.

## DNS (Squarespace, all CNAME)

| Host | Data |
|---|---|
| `ashdodbonded` | `mnjlabs-alb-1240948101.us-east-1.elb.amazonaws.com` |
| `_40270084df01c6be77302e6479add1fb.ashdodbonded` | `_15b1bc25aa30cfbc397d7c0d69b3a85f.wzccmgtwzk.acm-validations.aws` |
| `ym6j7zlft7ic3hl6fomcrxfjqe7r2qnt._domainkey.ashdodbonded` | `ym6j7zlft7ic3hl6fomcrxfjqe7r2qnt.dkim.amazonses.com` |
| `mxllordclf2zqx5dppawazhiodod6sym._domainkey.ashdodbonded` | `mxllordclf2zqx5dppawazhiodod6sym.dkim.amazonses.com` |
| `zql4xy3jv2zdrqjm25k4iyc2fpozw2tu._domainkey.ashdodbonded` | `zql4xy3jv2zdrqjm25k4iyc2fpozw2tu.dkim.amazonses.com` |

## Scripts

| Script | What it does |
|---|---|
| `provision.sh` | Creates the resources above and prints the DNS records; safe to repeat |
| `dbcopy.sh` | Copies the live sclad data (read only). `RESET=yes` **deletes** the data here first. Default e-mail recipients are unticked |
| `deploy.sh` | Tests, builds, deploys |
| `domain.sh` | Once, after the DNS records exist: attaches the certificate |

## Sign-in

Users and passwords were copied, so the sclad sign-in works here. `ashdod-bonded/admin-password` is used only for an empty database.

## Database connections

`bearing-pg` allows 79 connections and all apps together used 66 on 2026-12-16. This app therefore keeps 1 open and
uses at most 4 (`SPRING_DATASOURCE_HIKARI_*`). Enlarge the server or lower the other pools before raising this.

## Taking over fixes from sclad

```bash
git fetch sclad && git merge sclad/main
```

Pushing to sclad is blocked in this clone (the push address is invalid on purpose).
