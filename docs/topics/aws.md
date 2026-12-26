# AWS for a Java developer

Written for interviews, not for certification. Nothing here was run in an AWS account. Many study notes online date from about 2020, so corrections to them are marked. Limits and prices change; check the AWS page before you rely on a number.

## Core ideas

### Region vs Availability Zone?

A region is a geographic area. Each AZ in it is one or more separate data centres. Run in at least two AZs for high availability.

!!! info "Correction"

    Older notes say an AZ is a single data centre.

### What is the shared responsibility model?

AWS secures the cloud (hardware, network, managed services). You secure what you put in it: data, access, configuration, and patches on your EC2 machines.

### IAM user, group, role, policy?

A user is a long-term identity, a group holds users, and a policy is a JSON list of permissions. A role gives **temporary** credentials to a person or service. Give people single sign-on, and give applications roles. An explicit Deny always wins.

### How does a Spring Boot app get AWS credentials?

From the role attached to its EC2 instance, ECS task, EKS pod or Lambda. The SDK finds them by itself. Never put access keys in code, properties files or images.

## Compute

### EC2, ECS, EKS or Lambda?

| Choice | You manage | Good for |
|---|---|---|
| EC2 | The whole machine | Legacy or special software |
| ECS on Fargate | Only containers | Most Spring Boot services |
| EKS | Kubernetes set-up | Teams already using Kubernetes |
| Lambda | Only code | Short, event-driven work (15 minutes at most) |

### How do you deal with Java cold starts on Lambda?

SnapStart (starts from a saved snapshot), provisioned concurrency, or a GraalVM native image. Also keep dependencies few and create clients outside the handler.

### EC2 buying options?

On-Demand (flexible), Savings Plans or Reserved (1 or 3 years, cheaper), Spot (cheapest, can be taken away with two minutes' notice), Dedicated Hosts (licensing).

!!! info "Correction"

    Spot blocks and Scheduled Reserved Instances, both in many older notes, are no longer offered.

### How does auto scaling work?

An Auto Scaling group keeps between a minimum and maximum number of instances, usually by target tracking, for example 50% CPU. Unhealthy instances are replaced.

!!! info "Correction"

    Use launch templates; launch configurations are the old way.

### ALB vs NLB?

ALB works at HTTP level and routes by path, host or header. NLB works at TCP/UDP level, with very low latency and a fixed IP per AZ. API Gateway adds API keys, throttling and usage plans.

!!! warning "Trap"

    Behind an ALB, the client's IP is in `X-Forwarded-For`.

## Storage

### S3, EBS, EFS?

S3 stores objects over HTTP and has no practical total limit. EBS is a disk for an instance, tied to one AZ. EFS is a shared file system for many Linux machines.

!!! info "Correction"

    For general use choose `gp3` over `gp2`: its speed does not depend on its size.

### Is S3 consistent?

Yes. Since December 2020, a read after a write or delete returns the latest data. Older notes that say "eventually consistent" are out of date.

### How do users upload large files?

Your service returns a short-lived **pre-signed URL** and the browser uploads straight to S3. Use multipart upload for big files.

### How do you secure and tidy a bucket?

Keep Block Public Access on, serve files through CloudFront, and restrict access with IAM and bucket policies. New objects are encrypted by default. Lifecycle rules move old files to cheaper classes or delete them.

## Databases

### RDS vs Aurora vs DynamoDB?

RDS runs standard engines, including Oracle and PostgreSQL. Aurora is AWS's MySQL- and PostgreSQL-compatible engine with faster failover and storage that grows by itself. DynamoDB is key-value: fast at any size, but you must know your queries first.

### Multi-AZ vs read replica?

Multi-AZ is for **availability**: a standby copy with automatic failover. A read replica is for **read traffic** and is copied asynchronously, so it can lag. A classic Multi-AZ standby does not serve reads.

### How do you choose a DynamoDB key?

Pick a partition key with many different values, such as customer id. A key like "status" sends traffic to one partition. Add a sort key for ranges and a global secondary index for other queries.

## Messaging

### SQS vs SNS vs EventBridge vs Kinesis?

SQS: a queue, each message handled by one consumer. SNS: publish to many subscribers. EventBridge: routes events by rules. Kinesis: an ordered stream you can replay, like Kafka (MSK is managed Kafka).
A common design is SNS to several SQS queues, so each service has its own copy.

### What is the visibility timeout?

After a consumer receives a message, others cannot see it for that time. If it is not deleted by then, it comes back. Set it longer than your processing time.

### Standard vs FIFO queue?

Standard: at-least-once, order not guaranteed. FIFO: ordered within a message group, with duplicates removed inside a 5-minute window.

!!! warning "Trap"

    Make consumers idempotent either way, and add a dead-letter queue.

!!! info "Correction"

    The maximum message size is now 1 MiB, not 256 KB ([AWS, August 2025](https://aws.amazon.com/about-aws/whats-new/2025/08/amazon-sqs-max-payload-size-1mib)).

## Network

### Public vs private subnet?

A public subnet has a route to an internet gateway. Put load balancers there, and apps and databases in private subnets. A NAT gateway lets private machines call out.

### Security group vs network ACL?

A security group protects an instance, is **stateful** (replies are allowed automatically) and has only allow rules. A network ACL protects a subnet, is **stateless**, and has allow and deny rules.

!!! tip "Tip"

    Allow the database port only from the app's security group, not from an IP range.

### App times out vs "connection refused"?

A timeout usually means a security group or route problem. "Refused" means you reached the machine but nothing listens on that port.

### How do you call S3 without the internet?

A gateway VPC endpoint. It also avoids NAT charges.

## Operations

### CloudWatch vs CloudTrail vs X-Ray?

CloudWatch: metrics, logs, alarms. CloudTrail: who called which AWS API. X-Ray: request traces.

### Where do secrets go?

Secrets Manager (can rotate them) or SSM Parameter Store (cheaper, simpler). KMS manages the encryption keys.

### How do you deploy with no downtime?

Rolling, blue/green (switch traffic, quick rollback) or canary (a small share first). Database changes must work with both the old and new version.

### How do you cut the bill?

Find the largest items in Cost Explorer. Then right-size, use Savings Plans for steady load and Spot for batch work, delete unused disks and IPs, and set log retention. NAT and cross-AZ traffic are common surprises.

### What are the six pillars of the Well-Architected Framework?

Operational excellence, security, reliability, performance efficiency, cost optimisation, sustainability. Older notes list five; sustainability was added in 2021.

## Scenario: put a Spring Boot app on AWS

Route 53, then CloudFront for static files, then an ALB in public subnets. ECS on Fargate in private subnets across two AZs. RDS Multi-AZ, ElastiCache for hot data, SQS for slow work, S3 for files. Secrets Manager for the password, CloudWatch alarms, and a pipeline that builds the image, pushes it to ECR and deploys. Say why you chose each part, and what you would leave out for a small app.
