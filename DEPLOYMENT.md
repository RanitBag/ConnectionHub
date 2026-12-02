# Deploying ConnectionHub on AWS (EC2 + Docker Compose)

> **New to AWS?** Follow [AWS_SETUP_GUIDE.md](AWS_SETUP_GUIDE.md) instead. It is a click-by-click beginner guide, and one script ([`deploy/aws/setup.sh`](deploy/aws/setup.sh)) does steps 1–5 and 8 below for you.

The whole stack runs on one EC2 instance with `docker compose`. Once set up, every push to `main` deploys automatically (step 8).

| Container | Purpose | Exposed |
|---|---|---|
| `api-gateway` | Single entry point, JWT auth | **port 8080** (public) |
| `discovery-server` | Eureka service registry | internal |
| `user-service`, `posts-service`, `connections-service`, `notification-service`, `uploader-service` | Business services | internal |
| `postgres` | `userDB`, `postsDB`, `notificationDB` | internal |
| `kafka` | Events between services (single-node KRaft) | internal |
| `neo4j` | Connections graph | internal |

Uploaded files go to **Amazon S3**.

---

## 1. Create the S3 bucket

1. S3 → **Create bucket** (e.g. `connectionhub-uploads`) in your region (e.g. `ap-south-1`).
2. The uploader returns plain object URLs, so the objects must be publicly readable:
   * Under **Block public access**, untick *Block public access to buckets and objects granted through new public bucket policies* and *…any public bucket policies*.
   * **Permissions → Bucket policy**:

     ```json
     {
       "Version": "2012-10-17",
       "Statement": [{
         "Sid": "PublicReadUploads",
         "Effect": "Allow",
         "Principal": "*",
         "Action": "s3:GetObject",
         "Resource": "arn:aws:s3:::connectionhub-uploads/*"
       }]
     }
     ```

## 2. Create an IAM role for the instance

IAM → Roles → **Create role** → trusted entity *AWS service / EC2*, with this inline policy:

```json
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Action": ["s3:PutObject"],
    "Resource": "arn:aws:s3:::connectionhub-uploads/*"
  }]
}
```

With the role attached, the uploader picks up credentials automatically. No access keys are needed in `.env`.

## 3. Launch the EC2 instance

* **AMI:** Amazon Linux 2023
* **Type:** `t3.xlarge` (16 GB) recommended. The containers' memory limits add up to about 7 GB, so 8 GB (`t3.large`, or `m7i-flex.large` on a Free plan account) is the bare minimum.
* **Storage:** 30 GB gp3
* **IAM instance profile:** the role from step 2
* **Advanced details → Metadata response hop limit:** `2`. Containers need this to reach the instance role through IMDSv2. AL2023 already defaults to 2.
* **Security group inbound:**
  * `22` from *your IP only*
  * `8080` from `0.0.0.0/0`, or only from your load balancer (see step 7)

  Do **not** open 5432, 7687, 9092 or 8761. Those ports aren't published by compose anyway.

## 4. Install Docker on the instance

```bash
ssh -i your-key.pem ec2-user@<public-ip>
```

```bash
sudo dnf install -y docker git
sudo systemctl enable --now docker
sudo usermod -aG docker ec2-user
```

```bash
sudo mkdir -p /usr/local/lib/docker/cli-plugins
sudo curl -SL https://github.com/docker/compose/releases/latest/download/docker-compose-linux-x86_64 \
  -o /usr/local/lib/docker/cli-plugins/docker-compose
sudo chmod +x /usr/local/lib/docker/cli-plugins/docker-compose
```

Log out and back in so the `docker` group applies, then check with `docker compose version`.

## 5. Configure and start

```bash
git clone https://github.com/RanitBag/ConnectionHub.git
cd ConnectionHub
cp .env.example .env
nano .env
```

In `.env`, set at least:

* `JWT_SECRET_KEY`: at least 32 random characters. Generate one with `openssl rand -base64 48`.
* `POSTGRES_PASSWORD`, `NEO4J_PASSWORD` (8+ characters)
* `AWS_REGION`, `AWS_S3_BUCKET_NAME`

Build and start everything. The first build downloads Maven dependencies and takes several minutes.

```bash
docker compose up -d --build
```

The services take 1–2 minutes to register with Eureka. Check progress with:

```bash
docker compose ps
```

```bash
docker compose logs -f api-gateway
```

## 6. Smoke test

```bash
curl -i -X POST http://<public-ip>:8080/api/v1/users/auth/signup \
  -H 'Content-Type: application/json' \
  -d '{"name":"alice","email":"alice@example.com","password":"pass1234"}'
```

```bash
TOKEN=$(curl -s -X POST http://<public-ip>:8080/api/v1/users/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"alice@example.com","password":"pass1234"}')
```

```bash
curl -i -H "Authorization: Bearer $TOKEN" \
  -F 'post={"content":"hello from AWS"};type=application/json' \
  -F file=@some-image.png \
  http://<public-ip>:8080/api/v1/posts/core
```

The last response contains the S3 URL of the uploaded image (`imageUrl`).

The same flow is easier to show in the browser. See *API documentation (Swagger UI)* below.

## API documentation (Swagger UI)

The gateway serves one Swagger UI for the whole system:

**`http://<public-ip>:8080/swagger-ui.html`**

Use the **Select a definition** dropdown (top right) to switch between **User**, **Posts**, **Connections** and **Notifications**. Every request made with "Try it out" goes through the API gateway, exactly as a real client's would.

### Demo walkthrough

1. **User Service → `POST /auth/signup`**: click *Execute*. The example body is pre-filled. Returns `201` with the new user. Behind the scenes, a Kafka event adds the user to the Neo4j graph.
   Try it once with an invalid body, e.g. a blank name or a short password: input validation returns `400` listing every problem.
2. **`POST /auth/login`**: *Execute*. Copy the token from the response body, without the quotes.
3. Click **Authorize** (top right), paste the token and click *Authorize*. The token is kept when you switch services or reload the page.
   **`GET /core/me`** now returns your own profile, read from the JWT.
4. **Connections Service → `GET /core/{userId}/first-degree`**: this returns `401` without the token and `200` with it, which shows the gateway's JWT filter at work.
5. Sign up a second user and find them with **User Service → `GET /core/search?name=...`**. It's paginated and returns public profiles only (no emails). Send them a connection request (**Connections Service → `POST /core/request/{userId}`**). Log in as the other user: **`GET /core/requests/received`** shows who is waiting, and **`POST /core/accept/{userId}`** connects you. Both users get a notification through Kafka. If both users request each other, they are connected straight away (`"status": "CONNECTED"`).
   With a few users connected, **`GET /core/suggestions`** ("people you may know") returns friends of your friends, ranked by mutual connections, and **`GET /core/{userId}/mutual`** lists the connections you share. This is the 2-hop graph query that shows why the connections live in Neo4j.
6. **Posts Service → `POST /core`**: put `{"content": "..."}` in `post` (up to 3000 characters). Optionally choose an image in `file` (JPEG, PNG, GIF or WebP, max 5 MB); text-only posts work too. *Execute*. The image goes through the uploader service to **S3**, the response includes its `imageUrl`, and your connections get a notification through Kafka.
   A non-image file, even one renamed to `.png`, is rejected with `400`, because the service checks the file's actual bytes.
7. **`POST /likes/{postId}`**: like the post. Kafka carries the event to the notification service, which notifies the post's author.
8. **`GET /core/feed`**: your home feed, with your connections' posts and your own, newest first and paginated. Each post shows `likeCount` and `likedByMe`. The posts service gets your connections from the connections service (Neo4j), then loads all their posts in one query.
9. **`DELETE /core/{postId}`**: deleting your own post returns `204`; anyone else's returns `403 Forbidden`. The gateway checks *who you are* (authentication); the service checks *what you may do* (authorization).
10. **Notification Service → `GET /core`**: everything above produced notifications through Kafka. You'll see new posts from connections, likes, and connection requests sent and accepted, each with a `type`, who triggered it and the related post. **`GET /core/unread-count`** feeds a bell badge; **`PATCH /core/{id}/read`** and **`PATCH /core/read-all`** clear it.
    Behind the scenes, Kafka events that fail are retried, then parked in a `<topic>.DLT` dead-letter topic instead of blocking the consumer, and redelivered events are ignored.

Public endpoints: signup, login and the OpenAPI specs (`/api/v1/*/v3/api-docs`). Everything else requires the JWT. That includes the User Service profile endpoints under `/api/v1/users/core/**`, where the gateway also strips any client-supplied `X-User-Id` header.

## 7. Production hardening (recommended)

* **HTTPS:** put an Application Load Balancer in front, with an ACM certificate on 443 forwarding to the instance on 8080. Then restrict the instance's 8080 to the ALB security group.
* **Managed data stores:** to move off the bundled containers, set `POSTGRES_HOST` (RDS PostgreSQL, with the three databases created) and/or `KAFKA_BOOTSTRAP_SERVERS` (Amazon MSK) in `.env`. You can then stop the matching containers.
* **Backups:** the data lives in the Docker volumes `connectionhub_postgres-data`, `connectionhub_neo4j-data` and `connectionhub_kafka-data`. Snapshot the EBS volume, or use RDS.
* **Restart on reboot:** every container has `restart: unless-stopped`, and the Docker service is enabled, so the stack comes back after a reboot.

## 8. CI/CD with GitHub Actions

`.github/workflows/ci-cd.yml` automates everything after the one-time setup below.

| Trigger | What runs |
|---|---|
| Any push, or a PR to `main` | **test**: builds and tests all 7 services (with a Postgres service container) |
| Push to `main` | **test**, then **build**: one Docker image per service, pushed to ECR as `connectionhub/<service>:<commit-sha>` and `:latest` |
| | then **deploy**: AWS Systems Manager runs [`deploy/deploy.sh`](deploy/deploy.sh) on the instance. It checks out that commit, pulls those exact images, restarts the stack and waits until all 6 services are UP in Eureka. If they aren't, the job fails and prints the logs. |
| *Actions → CI/CD → Run workflow* with `deploy_sha` | **Rollback**: deploys the images of an earlier commit, with no rebuild |

GitHub logs in to AWS through **OIDC**, so no AWS keys are stored in GitHub. The deploy goes through **SSM**, so port 22 never has to be open to GitHub.
Until `AWS_ROLE_ARN` is set, only the test job runs; build and deploy show as *skipped*.

### 8.1 Allow GitHub to assume an AWS role

1. IAM → **Identity providers** → *Add provider* → OpenID Connect
   * Provider URL: `https://token.actions.githubusercontent.com`
   * Audience: `sts.amazonaws.com`
2. IAM → Roles → **Create role** → *Web identity* → that provider, audience `sts.amazonaws.com`. Name it e.g. `connectionhub-github-deploy`.
   Then edit its **trust policy** so only this repo's `main` branch and `production` environment can use it:

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [{
       "Effect": "Allow",
       "Principal": { "Federated": "arn:aws:iam::<ACCOUNT_ID>:oidc-provider/token.actions.githubusercontent.com" },
       "Action": "sts:AssumeRoleWithWebIdentity",
       "Condition": {
         "StringEquals": {
           "token.actions.githubusercontent.com:aud": "sts.amazonaws.com",
           "token.actions.githubusercontent.com:sub": [
             "repo:RanitBag/ConnectionHub:ref:refs/heads/main",
             "repo:RanitBag/ConnectionHub:environment:production"
           ]
         }
       }
     }]
   }
   ```

3. Give the role this **inline permissions policy**. Replace `<REGION>`, `<ACCOUNT_ID>` and `<INSTANCE_ID>`.

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [
       { "Sid": "EcrLogin", "Effect": "Allow", "Action": "ecr:GetAuthorizationToken", "Resource": "*" },
       {
         "Sid": "EcrPush",
         "Effect": "Allow",
         "Action": [
           "ecr:DescribeRepositories", "ecr:CreateRepository", "ecr:PutLifecyclePolicy",
           "ecr:BatchCheckLayerAvailability", "ecr:BatchGetImage", "ecr:GetDownloadUrlForLayer",
           "ecr:InitiateLayerUpload", "ecr:UploadLayerPart", "ecr:CompleteLayerUpload", "ecr:PutImage"
         ],
         "Resource": "arn:aws:ecr:<REGION>:<ACCOUNT_ID>:repository/connectionhub/*"
       },
       {
         "Sid": "DeployViaSsm",
         "Effect": "Allow",
         "Action": "ssm:SendCommand",
         "Resource": [
           "arn:aws:ec2:<REGION>:<ACCOUNT_ID>:instance/<INSTANCE_ID>",
           "arn:aws:ssm:<REGION>::document/AWS-RunShellScript"
         ]
       },
       { "Sid": "ReadDeployResult", "Effect": "Allow", "Action": "ssm:GetCommandInvocation", "Resource": "*" }
     ]
   }
   ```

### 8.2 Let the instance receive deploys

Attach these AWS-managed policies to the **instance role** from step 2:

* `AmazonSSMManagedInstanceCore`: lets Systems Manager run the deploy command. The SSM agent is pre-installed on Amazon Linux 2023.
* `AmazonEC2ContainerRegistryReadOnly`: lets the instance pull images from ECR.

Then check that the instance shows up under **Systems Manager → Fleet Manager** as *Online*. This can take a few minutes after you attach the policy.

On the instance, keep the checkout and `.env` from step 5. The pipeline checks out each deployed commit there and passes `IMAGE_REGISTRY` and `IMAGE_TAG` itself, so you don't need to set them in `.env`.

### 8.3 Configure the GitHub repository

1. **Settings → Environments → New environment** `production`. Optionally add *Required reviewers* so each deploy waits for approval.
2. **Settings → Secrets and variables → Actions → Variables** (repository variables; nothing here is secret):

   | Variable | Example | Required |
   |---|---|---|
   | `AWS_ROLE_ARN` | `arn:aws:iam::123456789012:role/connectionhub-github-deploy` | yes |
   | `AWS_REGION` | `ap-south-1` | yes |
   | `EC2_INSTANCE_ID` | `i-0abc123def4567890` | yes |
   | `APP_DIR` | `/home/ec2-user/ConnectionHub` (default) | no |
   | `DEPLOY_USER` | `ec2-user` (default) | no |

Push to `main` (or merge a PR) and watch the run under **Actions**.

### Rolling back

Go to **Actions → CI/CD → Run workflow** on `main`, and set `deploy_sha` to the commit you want back. ECR keeps the last 30 images per service.

## Updating by hand

Without the pipeline, pull the code on the server and rebuild there:

```bash
git pull
docker compose up -d --build
```

Or deploy images that are already in ECR:

```bash
IMAGE_REGISTRY=<account>.dkr.ecr.<region>.amazonaws.com/connectionhub IMAGE_TAG=<sha> AWS_REGION=<region> bash deploy/deploy.sh
```
