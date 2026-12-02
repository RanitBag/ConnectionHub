# Deploy ConnectionHub on AWS: beginner guide

No AWS experience needed. One script creates everything in AWS for you, and GitHub Actions builds and deploys the app.
Expect about **45 minutes** the first time, most of it waiting.

**What you'll end up with:** your app running on a server in AWS, with Swagger UI at
`http://<your-ip>:8080/swagger-ui.html`. Every push to `main` redeploys it automatically.

> **Cost:** the server (`m7i-flex.large`, 2 vCPU and 8 GB of memory) costs roughly **$2–3 per day while it is running**, plus a few dollars a month for its disk and IP address. That works out to about $65–80/month if you never stop it. Prices vary by region; see the EC2 pricing page.
> On an AWS **Free plan** account, this comes out of your credits (shown on Console Home under *Cost and usage*). `m7i-flex.large` is used because the Free plan only allows certain instance types.
> **Stop the server when you aren't using it** (Part 9). That brings the cost down to a few dollars a month. When you're completely done, delete everything (Part 10).

---

## Part 1: Create an AWS account (10 min, one time)

1. Go to **https://aws.amazon.com** and click **Create an AWS Account**.
2. Enter your email and an account name (e.g. `ranit-projects`), and verify the email.
3. Choose **Personal** account, fill in your details, and add a credit or debit card. AWS may make a small temporary charge to verify it.
4. Verify your phone number.
5. Choose the **Basic support – Free** plan.
6. Click **Go to the AWS Management Console** and sign in as **Root user** with your email and password.

> **Brand-new accounts are verified first.** This can take **up to 2 days**, and until it's done CloudShell shows *"Unable to create the environment. Your account verification is in progress"*, and servers can't be launched. You can do Parts 2, 3 and 5.1 in the meantime. AWS emails you when the account is ready; then continue with Part 4.

## Part 2: Protect the account (5 min, one time)

**Turn on MFA** (a second login factor, so a stolen password isn't enough):

1. Click your account name (top right) → **Security credentials**.
2. Under **Multi-factor authentication (MFA)**, click **Assign MFA device**.
3. Name it, choose **Authenticator app**, and scan the QR code with Google Authenticator, Microsoft Authenticator or Authy. Enter two codes in a row.

**Set a spending alert**, so a forgotten server can't surprise you:

1. In the search bar at the top, type **Budgets** and open it.
2. Click **Create budget** → **Use a template (simplified)** → **Monthly cost budget**.
3. Budget amount: e.g. **20** (USD). Email recipients: your email. Click **Create budget**.

You'll get an email when you reach 85% and 100% of that amount.

## Part 3: Choose a region (1 min)

At the top right of the console, next to your account name, there's a region menu (e.g. *N. Virginia*).
Pick the one closest to you, for example **Asia Pacific (Mumbai) ap-south-1**.

> Always use this same region. If things "disappear" in the console, check the region menu first.

## Part 4: Create everything with the setup script (10 min)

1. Open **CloudShell**: click the **`>_`** icon in the top bar, next to the search box, or search for *CloudShell*.
   A terminal opens at the bottom of the page. It's already logged in to your account; give it about 30 seconds the first time.
2. Paste these two commands (right-click → Paste, or Ctrl+Shift+V), pressing **Enter** after each:

   ```bash
   git clone https://github.com/RanitBag/ConnectionHub.git
   ```

   ```bash
   bash ConnectionHub/deploy/aws/setup.sh
   ```

3. Wait about 5 minutes. You'll see 7 steps, each with green ✔ ticks. The script creates:
   * an **S3 bucket** for uploaded images;
   * an **EC2 server** with Docker installed, plus a fixed public IP;
   * a **firewall rule** opening port 8080;
   * **IAM roles**: permissions for the server, and for GitHub to deploy.

4. At the end, it prints something like this. **Keep this window open, or copy the text somewhere:**

   ```
   AWS_ROLE_ARN      arn:aws:iam::123456789012:role/connectionhub-github-deploy
   AWS_REGION        ap-south-1
   EC2_INSTANCE_ID   i-0abc123def4567890

   http://13.233.10.20:8080/swagger-ui.html
   ```

> If you see a red **ERROR**, it explains what to fix. Fix it and run the same command again; the script reuses what it already created.

## Part 5: Connect GitHub (5 min)

Open your repository on GitHub: **https://github.com/RanitBag/ConnectionHub**

**5.1 Create the `production` environment**

1. Click **Settings** (top tab of the repository) → **Environments** (left menu) → **New environment**.
2. Name it exactly **`production`** → **Configure environment**. There's nothing else to set on this page.

**5.2 Add the three variables**

1. **Settings** → **Secrets and variables** (left menu) → **Actions**.
2. Open the **Variables** tab (not *Secrets*) → **New repository variable**.
3. Add each of these, using the values printed by the script in Part 4:

   | Name | Value (example) |
   |---|---|
   | `AWS_ROLE_ARN` | `arn:aws:iam::123456789012:role/connectionhub-github-deploy` |
   | `AWS_REGION` | `ap-south-1` |
   | `EC2_INSTANCE_ID` | `i-0abc123def4567890` |

   These aren't passwords. GitHub logs in to AWS with a short-lived token, so no AWS keys are ever stored in GitHub.

## Part 6: Deploy (15–20 min, mostly waiting)

1. In the repository, open the **Actions** tab → **CI/CD** (left) → **Run workflow** (right) → branch **main** → **Run workflow**.
2. Click the new run to follow it:
   * **Test** jobs (7): build and test each service.
   * **Build image** jobs (7): build Docker images and push them to Amazon ECR, AWS's image store.
   * **Deploy to EC2**: tells your server to download the images and start the app.
3. When everything is green ✔, the app is live.

From now on, **every push or merge to `main` deploys automatically**.

## Part 7: Open Swagger UI and try it

Open the URL the script printed: **`http://<your-ip>:8080/swagger-ui.html`**

Follow the demo walkthrough in [DEPLOYMENT.md → API documentation (Swagger UI)](DEPLOYMENT.md#api-documentation-swagger-ui):
signup → login → **Authorize** → call the protected APIs → create a post with an image (it lands in your S3 bucket).

> It's `http://`, not `https://`. Some browsers try https first; type `http://` explicitly.

## Part 8: Look inside the server (when needed)

You don't need SSH keys. In the console:

1. Search **EC2** → **Instances** → tick **connectionhub** → **Connect** (top) → **Session Manager** tab → **Connect**.
2. A terminal opens in your browser. Run:

   ```bash
   sudo su - ec2-user
   ```

   ```bash
   cd ConnectionHub && docker compose ps
   ```

   To follow one service's logs (Ctrl+C to stop):

   ```bash
   docker compose logs -f --tail 100 posts-service
   ```

## Part 9: Stop and start the server (saves money)

* **Stop:** EC2 → Instances → tick **connectionhub** → **Instance state** → **Stop instance**.
  Your data stays, and you only pay for the disk and the IP address.
* **Start:** same menu → **Start instance**. The IP stays the same, and the app starts by itself after about 2 minutes.

Start it about 10 minutes before an interview, and open Swagger once to check it's working.

## Part 10: Delete everything (when you're done for good)

In CloudShell, in the same region:

```bash
bash ConnectionHub/deploy/aws/teardown.sh
```

Type `delete` to confirm. It removes the server, its data, the IP, the bucket, the images in ECR and the IAM roles.
Then, in GitHub, delete the three `AWS_*` variables so the pipeline stops trying to deploy.

---

## Troubleshooting

| What you see | What to do |
|---|---|
| CloudShell says the folder `ConnectionHub` already exists | Run `cd ConnectionHub && git pull && cd ..`, then the setup command again |
| Setup ERROR about **Block Public Access** | S3 console → **Block Public Access settings for this account** → **Edit** → untick the two "*public bucket policies*" boxes → Save → run setup again |
| Setup ERROR about **no default VPC** | Search **VPC** → **Your VPCs** → **Actions** → **Create default VPC** → run setup again |
| CloudShell: *Unable to create the environment. Your account verification is in progress* | The new account isn't verified yet (up to 2 days). Wait for AWS's email, then in CloudShell click **Actions → Delete** and open CloudShell again |
| Setup ERROR about the instance type: *not eligible for Free Tier*, *Unsupported* or *InsufficientInstanceCapacity* | On a Free plan account, use another Free-plan size: `INSTANCE_TYPE=c7i-flex.large bash ConnectionHub/deploy/aws/setup.sh` (4 GB, tight on memory). On a paid account, try `t3.large`, or another region. |
| GitHub run: **Build image** / **Deploy** show *skipped* | The `AWS_ROLE_ARN` variable is missing, or misspelled, or you created a *Secret* instead of a *Variable* |
| GitHub run: *Not authorized to perform sts:AssumeRoleWithWebIdentity* | The environment must be named exactly `production`, and the run must be on `main` |
| **Deploy** fails with *InvalidInstanceId* | The server isn't connected to Systems Manager yet. Wait 5 minutes and re-run the failed job |
| Swagger page doesn't load | Wait 2–3 minutes after a deploy or start. Check you used `http://` and port `8080`. Look at `docker compose ps` (Part 8) |
| Creating a post returns 500 | Part 8 → `docker compose logs uploader-service`. Usually the bucket name or region in `~/ConnectionHub/.env` |
| Server slow or services restarting | Not enough memory. Stop the instance → **Actions** → **Instance settings** → **Change instance type** → a larger size such as `t3.xlarge` (16 GB; needs a paid account) → Start |
