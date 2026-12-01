# Deploying ConnectionHub on AWS (EC2 + Docker Compose)

The whole stack runs on one EC2 instance with `docker compose`:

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
* **Type:** `t3.xlarge` (16 GB) recommended. The containers' memory limits add up to about 7 GB, so `t3.large` (8 GB) is the bare minimum.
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

The last response contains the S3 URL of the uploaded image.

## 7. Production hardening (recommended)

* **HTTPS:** put an Application Load Balancer in front, with an ACM certificate on 443 forwarding to the instance on 8080. Then restrict the instance's 8080 to the ALB security group.
* **Managed data stores:** to move off the bundled containers, set `POSTGRES_HOST` (RDS PostgreSQL, with the three databases created) and/or `KAFKA_BOOTSTRAP_SERVERS` (Amazon MSK) in `.env`. You can then stop the matching containers.
* **Backups:** the data lives in the Docker volumes `connectionhub_postgres-data`, `connectionhub_neo4j-data` and `connectionhub_kafka-data`. Snapshot the EBS volume, or use RDS.
* **Restart on reboot:** every container has `restart: unless-stopped`, and the Docker service is enabled, so the stack comes back after a reboot.

## Updating

```bash
git pull
docker compose up -d --build
```

### Optional: build once, pull on the server (ECR)

To avoid building on the instance, push images to ECR from your machine or from CI. First create one ECR repository per service: `discovery-server`, `api-gateway`, `user-service`, `posts-service`, `connections-service`, `notification-service`, `uploader-service`, each under a `connectionhub/` prefix.

```bash
aws ecr get-login-password --region ap-south-1 | docker login --username AWS --password-stdin <account>.dkr.ecr.ap-south-1.amazonaws.com
```

```bash
IMAGE_REGISTRY=<account>.dkr.ecr.ap-south-1.amazonaws.com/connectionhub docker compose build
```

```bash
IMAGE_REGISTRY=<account>.dkr.ecr.ap-south-1.amazonaws.com/connectionhub docker compose push
```

On the server, set `IMAGE_REGISTRY` in `.env`, give the instance role the `AmazonEC2ContainerRegistryReadOnly` policy, log in to ECR with the same command as above, then run:

```bash
docker compose pull
```

```bash
docker compose up -d --no-build
```
