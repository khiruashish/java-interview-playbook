### Region vs Availability Zone?
```bash
aws ec2 describe-availability-zones --region eu-central-1 --query 'AvailabilityZones[].[ZoneName,ZoneId]' --output text
# eu-central-1a  euc1-az2
# eu-central-1b  euc1-az3
# eu-central-1c  euc1-az1
```
The zones of a region are far enough apart that a fire or power cut hits only one, and close enough for a delay of one or two milliseconds, so a database can copy each write at once. Between regions it is more like 100 ms, so there you copy later. A detail few people know: "1a" can be a different building in another account; the zone **id** is the same for all. Choose the region by the law, the distance to the users, the price and the services on offer.

### What is the shared responsibility model?
| Service | AWS looks after | You look after |
|---|---|---|
| EC2 | Building, hardware, hypervisor | System updates, Java, firewall rules, your code |
| RDS | Also the system and database updates | Users, rights, encryption, network |
| Lambda, S3 | Almost everything below your code | Code, data, who has access |

The more a service does for you, the smaller your part. But two things always stay with you: your data and who may touch it. Nearly all the famous leaks were open buckets or stolen keys, not broken AWS systems. In an interview, use an example: "With EC2 I must patch Log4j **and** Linux; with Lambda only my libraries."

### IAM user, group, role, policy?
```json
{ "Version": "2012-10-17",
  "Statement": [
    { "Effect": "Allow", "Action": ["s3:GetObject", "s3:PutObject"], "Resource": "arn:aws:s3:::shop-invoices/*" },
    { "Effect": "Deny",  "Action": "s3:*", "Resource": "*", "Condition": { "Bool": { "aws:SecureTransport": "false" } } }
  ] }
```
Read it aloud: "may read and write files in this one bucket, and never without HTTPS". What is not allowed is forbidden, and a Deny beats every Allow. Attached to a role, this policy gives a program keys that expire by themselves after some hours. `"Action": "*"` on `"Resource": "*"` works at once and is the sentence you do not want in an interview. The root user gets MFA and is then left alone.

### How does a Spring Boot app get AWS credentials?
```java
// not run: needs an AWS account
@Bean
S3Client s3() { return S3Client.create(); }        // no key, no secret: the default chain finds the role

// where it looks: Java system properties, environment variables, web identity token (EKS),
// ~/.aws files (your laptop), container role (ECS), instance role (EC2)
```
The same code works everywhere: on your laptop it takes your login (`aws sso login`), and in the cloud the role. Two problems you may meet: an old `AWS_ACCESS_KEY_ID` in the environment wins over the role, and in ECS there are two roles. The *task role* is for your code; the *execution role* is for fetching the image and writing logs. `aws sts get-caller-identity` answers "who am I just now?".

### EC2, ECS, EKS or Lambda?
```yaml
# ECS on Fargate, in short: you describe a container, AWS finds a place for it
containerDefinitions:
  - name: shop
    image: 111122223333.dkr.ecr.eu-central-1.amazonaws.com/shop:1.4.2
    portMappings: [ { containerPort: 8080 } ]
    healthCheck: { command: [ "CMD-SHELL", "curl -f http://localhost:8080/actuator/health || exit 1" ] }
cpu: "512"
memory: "1024"
```
Think of the way in which you would travel: EC2 is your own car, ECS a taxi, EKS a bus company that you help to run, Lambda a ride by the minute. For a normal Spring Boot service with steady traffic, Fargate is a good answer: no machines to patch. Lambda is cheap at little traffic and becomes expensive under constant load. EKS pays off when the team already knows Kubernetes or needs its tools.

### How do you deal with Java cold starts on Lambda?
```java
// not run: needs AWS Lambda
public class Handler implements RequestHandler<SQSEvent, Void> {
    private static final DynamoDbClient DB = DynamoDbClient.create();      // once per copy, not per call
    @Override public Void handleRequest(SQSEvent event, Context context) {
        event.getRecords().forEach(r -> save(DB, r.getBody()));
        return null;
    }
}
```
A cold start is the time to fetch the code, start Java and set up Spring: often several seconds. With SnapStart, AWS does this once when you publish a version, stores the memory, and continues from that picture. Beware of what must not be the same in all copies: random seeds, open connections, one-time tokens. Ask also whether it matters: for a queue at night, nobody minds two seconds.

### EC2 buying options?
```text
Always on, for years    database, core service         Savings Plan (about 30 to 70% less)
Now and then            tests, new project             On-Demand
May be interrupted      build servers, batch, reports  Spot (up to about 90% less)
```
A typical mix: the base load on a Savings Plan, peaks On-Demand, batch work on Spot. Spot needs programs that can stop at any moment: the notice comes two minutes ahead, so the work must be cut into small pieces, with the state in a queue. Savings Plans are more flexible than Reserved Instances, because you promise an amount of money per hour and not a type of machine. Switch test systems off at night: that alone saves about two thirds.

### How does auto scaling work?
```bash
aws autoscaling put-scaling-policy --auto-scaling-group-name shop --policy-name cpu50 \
  --policy-type TargetTrackingScaling \
  --target-tracking-configuration '{"PredefinedMetricSpecification":{"PredefinedMetricType":"ASGAverageCPUUtilization"},"TargetValue":50}'
```
It works like a thermostat: you give the wanted value, and AWS adds or removes machines. Going up is quick, coming down slow, on purpose. New machines need minutes, so scaling does not help against a sudden rush; keep some room (that is why 50% and not 90%), or scale by the clock before a sale. CPU is the wrong measure if your application mostly waits for others; take requests per target or the length of the queue.

### ALB vs NLB?
```text
ALB  knows HTTP   /api/*  -> orders    /images/* -> web     host admin.example.com -> admin
NLB  knows TCP    port 5432 -> database proxy, a game server, MQTT, or a partner who needs a fixed IP
```
The ALB opens the request, so it can route, redirect to HTTPS, check a login and work with WAF. The NLB passes packets on without reading them, and therefore it is very fast and can handle millions of connections. If you see 502 from an ALB, the application closed the connection or answered wrongly; 503 means there is no healthy target; 504 means it was too slow. In Spring Boot, `server.forward-headers-strategy` makes the headers count.

### S3, EBS, EFS?
```java
// not run: needs an AWS account
s3.putObject(b -> b.bucket("shop-invoices").key("2026/12/7.pdf").contentType("application/pdf"), RequestBody.fromFile(path));
byte[] pdf = s3.getObjectAsBytes(b -> b.bucket("shop-invoices").key("2026/12/7.pdf")).asByteArray();
```
S3 has no real folders: `2026/12/7.pdf` is one long name. You cannot change the middle of a file, only replace it whole. EBS is a hard disk with a cable to one machine, right for a database. EFS is a network drive for many machines, handy when an old application wants a shared folder, but slower and dearer. For uploads, invoices and backups the answer is always S3.

### Is S3 consistent?
```java
// not run: needs an AWS account
s3.putObject(b -> b.bucket("shop").key("price.json"), RequestBody.fromString("{\"pen\":2}"));
String now = s3.getObjectAsBytes(b -> b.bucket("shop").key("price.json")).asUtf8String();     // always the new text

s3.putObject(b -> b.bucket("shop").key("job.lock").ifNoneMatch("*"), RequestBody.fromString("me")); // only if it does not exist
```
Until 2020, a program could read the old version just after writing, and there were libraries only to work around this. Now the newest is guaranteed, for lists of files too. What S3 still does not have is a lock: if two write at once, the later one wins. The last line helps: the write succeeds only if the file is not there yet, otherwise it answers 412.

### How do users upload large files?
```java
// not run: needs an AWS account
URL url = presigner.presignPutObject(b -> b
        .signatureDuration(Duration.ofMinutes(10))
        .putObjectRequest(r -> r.bucket("shop-uploads").key(userId + "/" + UUID.randomUUID()).contentType("video/mp4"))).url();
// browser: await fetch(url, { method: 'PUT', body: file, headers: { 'Content-Type': 'video/mp4' } })
```
The file never touches your server, so 2 GB is no problem for it. You choose the name, or a user could overwrite the file of another. The bucket needs a CORS rule for your website. After the upload, an S3 event starts the check: is it really a video, does it hold a virus? A pre-signed PUT cannot set a maximum size; a pre-signed POST can. From about 100 MB on, multipart uploads the pieces side by side and repeats only what failed.

### How do you secure and tidy a bucket?
```json
{ "Rules": [
  { "ID": "logs", "Status": "Enabled", "Filter": { "Prefix": "logs/" },
    "Transitions": [ { "Days": 30, "StorageClass": "STANDARD_IA" }, { "Days": 90, "StorageClass": "GLACIER" } ],
    "Expiration": { "Days": 365 } },
  { "ID": "unfinished", "Status": "Enabled", "Filter": {}, "AbortIncompleteMultipartUpload": { "DaysAfterInitiation": 7 } } ] }
```
The second rule removes something nobody sees: pieces of uploads that broke off. They do not appear in the list of files, but they do on the bill. Leave "Block Public Access" on even for a public website, and let only CloudFront read the bucket (Origin Access Control). If you really need public files, put them into a separate bucket, so that a mistake there costs nothing.

### RDS vs Aurora vs DynamoDB?
```text
"Orders with lines, reports, joins"                      PostgreSQL on RDS
"The same, but larger, many readers, quick failover"     Aurora
"Shopping baskets by user id, huge peaks on sale days"   DynamoDB
```
A good default is PostgreSQL, because it answers questions that you do not know yet. DynamoDB is the other way round: first list all queries, then design the table for them. A new question later may need a new index or a second copy of the data. In return, it is as fast with a billion entries as with a thousand, and nobody has to update a server. "We chose DynamoDB because it scales" is not enough; say which queries you had.

### Multi-AZ vs read replica?
```yaml
spring.datasource:
  url: jdbc:postgresql://shop.abc123.eu-central-1.rds.amazonaws.com:5432/shop          # Multi-AZ: same name after a failover
reporting.datasource:
  url: jdbc:postgresql://shop-replica.abc123.eu-central-1.rds.amazonaws.com:5432/shop  # another address, maybe a second behind
```
With Multi-AZ, each write goes to both sides before it counts, and on failure the **name** moves to the other machine in one or two minutes. Your application must reconnect, so do not cache DNS for ever. A replica gets the changes later. The classic bug: save on the main one, read from the replica at once, and the new order is "missing". Many systems have both. Neither replaces a backup, since a wrong DELETE is copied faithfully.

### How do you choose a DynamoDB key?
```text
PK              SK                       data
CUSTOMER#7      PROFILE                  name, email
CUSTOMER#7      ORDER#2026-12-20#1001    total 25.00
CUSTOMER#7      ORDER#2026-12-24#1007    total 9.90

"last orders of customer 7":  PK = CUSTOMER#7 and SK begins_with ORDER#, descending, limit 10
```
All that belongs to a customer lies together and comes with one query, with no join. The date in the sort key gives the order for free. A partition can do about 1,000 writes a second, and with "status = OPEN" as key all of them would go to one: a hot partition. If you see a `Scan` in the code, something is wrong with the design: it reads, and bills, the whole table.

### SQS vs SNS vs EventBridge vs Kinesis?
```text
OrderPlaced ─> SNS topic ─┬─> SQS billing    ─> billing service
                          ├─> SQS warehouse  ─> warehouse service (off for an hour: its messages wait)
                          └─> SQS email      ─> email service
```
SNS alone would lose the message for a receiver that is off for too long; with a queue in between, it waits up to 14 days. A new receiver only needs a new queue, and the sender changes nothing. EventBridge does the same with filters by content and connections to many other services, though a bit slower. Kinesis or MSK is for streams: large amounts, in order, with the chance to read again. A rough rule: a task to SQS, a message to all to SNS, a stream to Kinesis.

### What is the visibility timeout?
```java
// not run: needs an AWS account
var messages = sqs.receiveMessage(b -> b.queueUrl(url).waitTimeSeconds(20).maxNumberOfMessages(10).visibilityTimeout(60)).messages();
for (var m : messages) {
    process(m.body());                                                             // under 60 seconds, all ten together
    sqs.deleteMessage(b -> b.queueUrl(url).receiptHandle(m.receiptHandle()));      // only now is it done
}
```
Receiving does not remove a message, it only hides it. If your program dies, the message comes back after 60 seconds, and nothing is lost. If you are just slow, it comes back as well, and someone else does the same work a second time. For Lambda, AWS advises six times the function's timeout. `waitTimeSeconds(20)` is "long polling": fewer empty answers and a smaller bill. In Spring, `@SqsListener` (Spring Cloud AWS) does all this.

### Standard vs FIFO queue?
```java
// not run: needs an AWS account
sqs.sendMessage(b -> b.queueUrl(fifoUrl)              // the name must end in .fifo
        .messageBody(json)
        .messageGroupId("order-1007")                 // in order within this order; others run side by side
        .messageDeduplicationId(eventId));            // the same id within five minutes is dropped
```
The group is like the key in Kafka. With one group for everything, only one message at a time is handled, and the queue becomes slow. If a message in a group fails, the following ones of that group wait. "Exactly once" holds for the queue and not for your work: a payment can still happen twice if your program dies before the delete. So use an event id in the database here too. Take a standard queue unless order really matters.

### Public vs private subnet?
```text
VPC 10.0.0.0/16
  public   10.0.1.0/24 (a)  10.0.2.0/24 (b)     0.0.0.0/0 -> internet gateway     load balancer, NAT
  private  10.0.11.0/24 (a) 10.0.12.0/24 (b)    0.0.0.0/0 -> NAT gateway          application
  data     10.0.21.0/24 (a) 10.0.22.0/24 (b)    no way out                        database
```
Nothing in the subnet itself says "public"; only its route table decides. So "why can nobody reach my machine?" has three possible answers: no route to the internet gateway, no public address, or a security group. Each layer exists in two zones. Private does not mean safe by itself, but an attacker can no longer knock directly at the database.

### Security group vs network ACL?
```bash
aws ec2 authorize-security-group-ingress --group-id sg-database --protocol tcp --port 5432 --source-group sg-app
```
"Whoever wears the badge `sg-app` may speak to the database." New application servers get the badge and are let in, without a word about IP addresses. Since the group remembers connections, the answer needs no rule. A network ACL does not remember: you must also allow the way back on ports 1024 to 65535, and this is a well-known source of strange timeouts. Most teams leave the ACL open and work with groups only.

### App times out vs "connection refused"?
```bash
nc -vz -w 5 db.internal 5432
# timed out            nobody answered: security group, ACL, route, wrong subnet
# Connection refused   the machine answered "no": program not running, or it listens on another port or on 127.0.0.1
# succeeded            the network is fine: look at the password, TLS, the database's own rules
```
A firewall in AWS throws the packet away silently, hence the long wait. A refusal comes at once. So the first question "slow or immediate?" already halves the search. If the name cannot be resolved, it is DNS. AWS has a tool for it, the VPC Reachability Analyzer, which names the rule that blocks. Flow logs show REJECT lines.

### How do you call S3 without the internet?
```yaml
S3Endpoint:
  Type: AWS::EC2::VPCEndpoint
  Properties:
    VpcId: !Ref Vpc
    VpcEndpointType: Gateway
    ServiceName: !Sub com.amazonaws.${AWS::Region}.s3
    RouteTableIds: [ !Ref PrivateRoutes ]
```
Private machines normally reach S3 through the NAT gateway, and that charges for each gigabyte. With this entry in the route table, the traffic stays inside AWS, and the gateway endpoint costs nothing. It exists for S3 and DynamoDB. Other services, such as SQS or Secrets Manager, have *interface* endpoints, which cost by the hour. A bucket policy can then say "only through this endpoint", so that stolen keys are of no use from outside.

### CloudWatch vs CloudTrail vs X-Ray?
```text
"The site is slow since ten."            CloudWatch    metrics: 5xx, latency; then the logs
"Which of the five services is slow?"    X-Ray         one request with the time of each step
"Who opened port 22 yesterday?"          CloudTrail    user, time, address, call AuthorizeSecurityGroupIngress
```
In CloudWatch Logs Insights: `fields @timestamp, @message | filter level = "ERROR" | sort @timestamp desc | limit 50`. Logs are kept for ever unless you set a time, and that shows on the bill. CloudTrail records changes by default, but reading S3 files only if you turn "data events" on. New projects send traces with OpenTelemetry, and X-Ray is one place to store them.

### Where do secrets go?
```yaml
# ECS task definition: the value is fetched at start-up and never stands in the image or in Git
secrets:
  - name: SPRING_DATASOURCE_PASSWORD
    valueFrom: arn:aws:secretsmanager:eu-central-1:111122223333:secret:shop/db-AbCdEf:password::
```
The role of the task must be allowed to read exactly this secret. Secrets Manager can change the password every month; a program that read it only at start-up then fails, so fetch it anew when the login fails, or use login by IAM role, where no password exists. Parameter Store with `SecureString` is cheaper and enough for much. Environment variables can be seen by anybody who may look at the task, so guard that right as well.

### How do you deploy with no downtime?
```sql
-- rename a column in three releases, so that old and new code can run at the same time
ALTER TABLE users ADD full_name VARCHAR(200);                  -- 1. add; the code writes both, reads the old one
UPDATE users SET full_name = name WHERE full_name IS NULL;     -- 2. fill in small steps; the code reads the new one
ALTER TABLE users DROP COLUMN name;                            -- 3. only when no old version is running
```
Changing traffic from one version to the next is the easy part; ALB, ECS and CodeDeploy do it. The hard part is the database, because during the change **both** versions use it, and after a rollback the old one must still work. This is called "expand and contract". The application must also stop politely (`server.shutdown=graceful`), or running requests are cut off. Canary: 5% of the users first, watch for ten minutes, then all.

### How do you cut the bill?
```bash
aws ce get-cost-and-usage --time-period Start=2026-11-01,End=2026-12-01 --granularity MONTHLY \
  --metrics UnblendedCost --group-by Type=DIMENSION,Key=SERVICE
aws ec2 describe-volumes --filters Name=status,Values=available --query 'Volumes[].[VolumeId,Size]' --output text   # disks nobody uses
```
Measure first, as with slow code: usually three services make up 80%. Quick wins: switch test systems off at night, delete disks without a machine, set how long logs are kept, S3 endpoint in place of NAT, Graviton (ARM) machines, on which Java runs without changes and for less. Tag everything with a team name, or nobody feels responsible. Set an AWS Budget with an alert on the first day, not after the first shock.

### What are the six pillars of the Well-Architected Framework?
| Pillar | A question it asks |
|---|---|
| Operational excellence | Can you release and roll back without fear? |
| Security | Who can read this data, and how would you notice misuse? |
| Reliability | What happens if one zone fails now? |
| Performance efficiency | Is this the right kind of service for the job? |
| Cost optimisation | What do you pay for that nobody uses? |
| Sustainability | Can the same work run on less? |

Do not recite the names; use them as a checklist after a design: "Let me check my drawing against reliability: the NAT gateway stands in one zone only." The pillars pull against each other, for instance reliability against cost, and saying which one matters more here is the real answer.

### What is an AMI, and why make your own?
```hcl
# Packer: build the picture in the pipeline, not by hand
source "amazon-ebs" "shop" {
  source_ami_filter { filters = { name = "al2023-ami-2023*-x86_64" }, owners = ["amazon"], most_recent = true }
  instance_type = "t3.small"
  ssh_username  = "ec2-user"
  ami_name      = "shop-{{timestamp}}"
}
build { sources = ["source.amazon-ebs.shop"]  provisioner "shell" { inline = ["sudo dnf -y install java-25-amazon-corretto-headless"] } }
```
Installing Java and tools at each start takes minutes, and on the day the download server is off, auto scaling fails too. With your own AMI, the machine is ready in under a minute. Do not repair running machines; build a new AMI and replace them ("immutable"). Then all are the same, and going back is simple. Never put passwords into an AMI, because copies can be shared. With containers, the image has taken over this role.

### What is user data?
```bash
#!/bin/bash
set -euxo pipefail
aws s3 cp s3://shop-releases/shop-1.4.2.jar /opt/shop/app.jar
systemctl enable --now shop
```
It runs as root and, by default, only at the very first start, not after a restart. If "nothing happens", look at `/var/log/cloud-init-output.log`; the first line `#!/bin/bash` is missing surprisingly often. The machine counts as healthy before the script has finished, so set the grace period of the Auto Scaling group long enough. Anyone on the machine can read user data, so no passwords in it.

### What is instance metadata?
```bash
TOKEN=$(curl -s -X PUT http://169.254.169.254/latest/api/token -H "X-aws-ec2-metadata-token-ttl-seconds: 60")
curl -s -H "X-aws-ec2-metadata-token: $TOKEN" http://169.254.169.254/latest/meta-data/instance-id
```
The attack behind the question is **SSRF**: your application offers "load a picture from this URL", and the attacker enters the address above. With version 1, your server fetched its own keys and showed them. In version 2, one must first send a PUT with a header, and most such holes cannot do that. Make it a duty with `HttpTokens: required`. And in your own code, check which addresses users may make you call.

### Stop vs terminate vs hibernate?
```bash
aws ec2 stop-instances --instance-ids i-0abc                                     # disk is kept (and paid for)
aws ec2 terminate-instances --instance-ids i-0abc                                # gone
aws ec2 modify-instance-attribute --instance-id i-0abc --disable-api-termination # protects important machines
```
A stopped machine costs no computing time, but its disk and a reserved IP do cost. It gets a new public address when it starts, unless it has an Elastic IP; the private one stays. Data on an instance store is lost already on stopping. Hibernate must be switched on when the machine is created. In an Auto Scaling group, a machine you stop is taken for ill and replaced.

### What are placement groups?
```bash
aws ec2 create-placement-group --group-name kafka --strategy partition --partition-count 3
# cluster:    same rack area, fastest network; one fault may hit them all
# spread:     each on other hardware, at most seven per zone
# partition:  broker 1 in partition 1, broker 2 in partition 2 ...: a broken rack takes only one
```
Normally you do not know what your machines stand next to, and usually it does not matter. It does if two copies of the same data are on one rack, because then one power supply takes both. For most web applications the answer is honest and short: "Two zones and an Auto Scaling group are enough; I would use this for Kafka or for scientific computing."

### Elastic IP: when do you need one?
```bash
aws ec2 describe-addresses --query 'Addresses[?AssociationId==null].PublicIp' --output text    # paid for and not used
```
A partner says: "Give us your address, and we will open our firewall." For calls going **out**, the fixed address of the NAT gateway is what you give them. For calls coming **in**, an NLB with fixed addresses or Global Accelerator is better than an address on one machine. Since 2024, every public IPv4 address costs money, used or not, so put machines into private subnets.

### Which scaling policies are there?
```text
target tracking   "keep 1,000 requests per machine"          the normal choice
step              CPU over 70%: +1, over 90%: +4             when the reaction must be stronger
scheduled         weekdays at 8:00 at least 10 machines      known peaks
predictive        learns from the last two weeks             daily rhythms; needs history
```
They can be combined: by the clock before a TV spot, target tracking for the rest. When several ask at the same time, the largest number wins. The most common trouble is flapping, up and down every few minutes, because new machines have high CPU while starting; the warm-up time prevents it. And think of what lies behind: 40 application servers with 20 connections each can bring down the database that 10 could not.

### An instance behind the ALB fails its health check. What happens?
```yaml
AutoScalingGroup:
  Type: AWS::AutoScaling::AutoScalingGroup
  Properties:
    HealthCheckType: ELB            # default is EC2: only "is the machine on?"
    HealthCheckGracePeriod: 120     # time to start Spring Boot
    TargetGroupARNs: [ !Ref ShopTargets ]
```
Without `ELB`, a machine whose Java has died stays there for ever, without traffic, paid for, and nobody replaces it. If the grace period is too short, machines are killed while still starting, in an endless circle. Let the check look at the application itself (`/actuator/health/liveness`) and not at the database: otherwise, one database problem makes **all** machines "ill" at the same time, and the group replaces them all, in vain.

### What are sticky sessions?
```yaml
spring:
  session.timeout: 30m          # with spring-session-data-redis on the classpath
  data.redis.host: shop-cache.abc123.euc1.cache.amazonaws.com
```
With stickiness, a cookie (`AWSALB`) always leads the user to machine 3. If machine 3 goes away, at a release or when scaling down, its users lose their basket and their login. New machines also stay empty, as the old users stick to the old ones. With the session in Redis, any machine will do. Stickiness is a fair stopgap for an old application that you may not change.

### What is Lambda concurrency?
```bash
# copies needed = calls per second x duration in seconds:  200/s x 0.5 s = 100
aws lambda put-function-concurrency --function-name import --reserved-concurrent-executions 20
```
Each copy handles one call at a time. If a function gets slower, from 0.5 to 5 seconds, it suddenly needs ten times as many copies and can use up the limit of the whole account; then functions of other teams are refused with 429 as well. So give important ones a reserve and limit the greedy ones. *Provisioned* concurrency is something else: copies kept warm, for which you also pay when idle.

### Why do Lambda and RDS not fit well together?
```java
// not run: needs AWS
var config = new HikariConfig();
config.setJdbcUrl("jdbc:postgresql://shop-proxy.proxy-abc123.eu-central-1.rds.amazonaws.com:5432/shop");   // the proxy, not the database
config.setMaximumPoolSize(1);              // one copy handles one call at a time
```
500 copies with a pool of ten each want 5,000 connections, and a medium PostgreSQL allows a few hundred. The function works in every test and fails on the first big day. RDS Proxy keeps a few connections to the database and shares them. A queue in front, with limited concurrency, is the second cure: the work then arrives at a speed the database can bear. With DynamoDB the question does not come up, since it works over HTTP.

### Block vs file vs object storage?
```text
block    "write 4 KB at position 81920"          EBS       a database, the system disk
file     open("/shared/report.xls"), lock it     EFS, FSx  several machines, one folder
object   PUT /bucket/report.xls (the whole file)  S3        pictures, backups, data for analysis
```
A hard disk, a shared drive and a parcel service: that is the picture. Changing one byte in a 1 GB file is nothing for block storage, but with S3 you send the whole gigabyte again. In return, S3 is reachable from anywhere, practically never loses data, and is by far the cheapest. Running a database on S3 or keeping millions of pictures on EBS are the two classic wrong choices.

### Which EBS types are there?
```bash
aws ec2 modify-volume --volume-id vol-0abc --volume-type gp3 --iops 6000 --throughput 250     # while it is running
```
`gp3` always gives 3,000 operations per second and lets you buy more, independent of size. With the old `gp2`, a small disk was a slow one; it had "burst credits", and when they were used up, the database became slow in the afternoon with no visible reason. This change needs no stop and is often cheaper too. You can make a disk larger, never smaller. And check the machine: a small instance type has its own limit, below that of the disk.

### What is an instance store?
```bash
lsblk                                   # nvme1n1  437G  the fast local disk
mkfs.xfs /dev/nvme1n1 && mount /dev/nvme1n1 /cache
```
There is no network in between, so it is many times faster than EBS and included in the price of some machine types (with a "d" in the name, such as `m7gd`). A restart keeps the data; stopping or a hardware fault deletes it. It suits data you can create again: temporary files, caches, or systems that keep several copies themselves, like Cassandra or Kafka. Never put the only copy of anything there.

### What is an EBS snapshot?
```bash
aws ec2 create-snapshot --volume-id vol-0abc --description "before the upgrade"
aws ec2 create-volume --snapshot-id snap-0abc --availability-zone eu-central-1b --volume-type gp3
```
Though only changes are saved, you may delete any old snapshot: AWS keeps the blocks that others still need. A new disk made from one is slow at first, because each block is fetched from S3 at its first use; important if you restore a database under pressure. A snapshot of a running database is like after a power cut: it must recover first. Let AWS Backup or a lifecycle policy make and delete them, not a person.

### S3 storage classes?
| Class | For | Catch |
|---|---|---|
| Standard | Used daily | Highest price per GB |
| Intelligent-Tiering | You do not know | A small fee per object |
| Standard-IA | About once a month | Fee for reading, at least 30 days |
| Glacier Instant Retrieval | About once a quarter, needed at once | At least 90 days |
| Glacier Flexible / Deep Archive | Law says ten years | Minutes to 48 hours to get it back |

"Cheaper" can turn out dearer: a million small files in IA, read every day, cost more than in Standard. Also, the move itself costs per file, so for very small files it never pays. If in doubt, Intelligent-Tiering. The replication over three zones is the same for all except One Zone-IA, which is only for data you can produce again.

### What do versioning and replication do?
```bash
aws s3api put-bucket-versioning --bucket shop-invoices --versioning-configuration Status=Enabled
aws s3api list-object-versions --bucket shop-invoices --prefix 2026/12/7.pdf
```
Deleting then only places a marker on top; remove the marker, and the file is back. That protects against slips and against ransomware, above all with Object Lock, where nobody can delete before a date. All versions cost money, so add a lifecycle rule for old ones. Replication copies only what comes **after** you turned it on, and it is no backup by itself: an overwritten file is copied as well.

### SSE-S3 vs SSE-KMS?
```java
// not run: needs an AWS account
s3.putObject(b -> b.bucket("shop-invoices").key("7.pdf")
        .serverSideEncryption(ServerSideEncryption.AWS_KMS).ssekmsKeyId("alias/invoices").bucketKeyEnabled(true), body);
```
SSE-S3 protects against someone carrying a disk out of the data centre. With KMS, there is a second lock: whoever has rights to the bucket but not to the key gets "Access Denied". CloudTrail shows each use of the key, and by disabling the key you make everything unreadable at once. Each call to KMS costs and has a limit per second; `bucketKeyEnabled` cuts that by far. "Access denied although the bucket policy is right" is often the key.

### When do you choose which database?
```text
1. What are the questions?   by key only -> DynamoDB      joins, reports -> PostgreSQL
2. How much, how fast?       up to some TB, thousands/s   -> PostgreSQL is enough
3. Which special need?       full text -> OpenSearch      yearly sums over billions -> Redshift, Athena
4. Who runs it?              each extra database needs someone who knows it at 3 a.m.
```
Start with one relational database and add others only when you can name the need. The special ones are mostly **copies**: the truth is in PostgreSQL, and events carry it to OpenSearch and Redis. PostgreSQL alone does JSON, simple full-text search and even vectors. In an interview, a small and well-founded choice beats a drawing with seven databases.

### Automated backup vs snapshot in RDS?
```bash
aws rds restore-db-instance-to-point-in-time --source-db-instance-identifier shop \
  --target-db-instance-identifier shop-restored --restore-time 2026-12-24T10:14:00Z
```
Somebody ran a DELETE without WHERE at 10:15. You restore the state of 10:14 as a **new** database and copy the lost rows back, so the orders since then are kept. That is possible to within about the last five minutes. If you delete a database, its automatic backups go with it unless you say otherwise; manual snapshots stay. Restoring a large one takes hours. Try it once a quarter and note how long it takes.

### DynamoDB: on-demand or provisioned?
```java
// not run: needs an AWS account
dynamo.createTable(b -> b.tableName("basket").billingMode(BillingMode.PAY_PER_REQUEST)
        .keySchema(k -> k.attributeName("pk").keyType(KeyType.HASH))
        .attributeDefinitions(a -> a.attributeName("pk").attributeType(ScalarAttributeType.S)));
```
Begin with on-demand: no planning, and nothing to pay when nobody comes. After some months you know the traffic; if it is steady, provisioned with auto scaling is cheaper. With provisioned, too many calls give `ProvisionedThroughputExceededException`; the SDK repeats a few times, and users feel it as slowness. In on-demand mode, set a maximum as well, so that an endless loop in your code does not become an expensive night.

### Global vs local secondary index in DynamoDB?
```java
// not run: needs an AWS account
var orders = dynamo.query(b -> b.tableName("shop").indexName("by-status")            // a global index
        .keyConditionExpression("#s = :open").expressionAttributeNames(Map.of("#s", "status"))
        .expressionAttributeValues(Map.of(":open", AttributeValue.fromS("OPEN"))));
```
A global index is really a second table that AWS keeps up to date, sorted by another key. So it costs storage and writes of its own, and it is a moment behind. A useful trick is the *sparse* index: only entries that have the attribute are in it. If you remove `openSince` when an order is finished, the index holds the open ones only and stays small. Local indexes limit the data per key to 10 GB, and nearly everybody uses global ones.

### What are DynamoDB Streams?
```java
// not run: needs AWS Lambda
public Void handleRequest(DynamodbEvent event, Context context) {
    for (var r : event.getRecords())
        if ("INSERT".equals(r.getEventName())) index(r.getDynamodb().getNewImage());      // may be called twice
    return null;
}
```
You save once, in the table, and everything else follows: search index, statistics, an email. It is the outbox pattern without your own table, since the change and its event cannot come apart. The order is right for each key, and the changes are kept for 24 hours. If the Lambda fails, it blocks this part of the stream and tries again, so set a limit of retries and a place for the failures.

### What is in a VPC?
```text
request ─> internet gateway ─> route table ─> ACL (subnet) ─> security group (machine) ─> your program
```
If a connection fails, follow this line from left to right. When you plan the address range, take a large one (`/16`), because you cannot renumber it later, and choose one that no other VPC or office uses: two networks with the same addresses can never be joined directly. In each subnet, AWS keeps five addresses for itself. Do not use the default VPC for real systems: all its subnets are public.

### NAT gateway vs internet gateway?
```yaml
PrivateRouteA: { Type: AWS::EC2::Route, Properties: { RouteTableId: !Ref PrivateA, DestinationCidrBlock: 0.0.0.0/0, NatGatewayId: !Ref NatA } }
PrivateRouteB: { Type: AWS::EC2::Route, Properties: { RouteTableId: !Ref PrivateB, DestinationCidrBlock: 0.0.0.0/0, NatGatewayId: !Ref NatB } }
```
The internet gateway is a door, the NAT gateway a letter box from the inside: you can post things but nobody can climb in. Private servers need it for updates and foreign APIs. Two entries, since a NAT gateway lives in **one** zone: with a single one, zone B loses its way out when zone A fails. It costs by the hour and per gigabyte, so send S3 traffic through an endpoint and pull images from ECR the same way.

### VPC peering vs Transit Gateway?
```text
peering                       transit gateway
A ── B                        A ─┐
B ── C      A cannot reach C  B ─┼─ TGW ─ office
A ── C      needs its own     C ─┘        one connection each
```
With 4 networks you need 6 peerings, with 10 already 45, and routes on both sides each time. The hub makes that simple and allows central rules, but it costs per connection and per gigabyte. For two networks with much traffic, peering is cheaper. If another team needs only **one** service and not the whole network, PrivateLink is the cleanest: it shows one port and nothing else.

### VPN vs Direct Connect?
```text
day 1      VPN: two tunnels over the internet, encrypted, up to about 1.25 Gbit/s each
month 2    Direct Connect: own line, 1 Gbit/s and more, even delay, cheaper per GB
always     the VPN stays as a spare
```
A company that moves its systems to AWS often begins with the VPN and orders the line at the same time. A question with a trap: is Direct Connect encrypted? Not by itself; private is not the same as secret. Run the VPN over it, use MACsec or simply TLS everywhere. And one line is one digger away from failure, so either two lines or the VPN behind it.

### Which Route 53 policies are there?
```json
{ "Name": "shop.example.com", "Type": "A", "SetIdentifier": "new", "Weight": 5,
  "AliasTarget": { "HostedZoneId": "Z215JYRZR1TBD5", "DNSName": "new-alb.eu-central-1.elb.amazonaws.com", "EvaluateTargetHealth": true } }
```
With a second record of weight 95, 5% of the users get the new version. DNS is a coarse tool, though: answers are cached, some for longer than allowed, so after a change old traffic goes on for minutes. For fine control, weights at the ALB are better. *Latency* sends people to the fastest region, *geolocation* by country, for example for legal reasons. *Failover* needs a health check, and a short TTL such as 60 seconds.

### CloudFront vs Global Accelerator?
```text
Cache-Control: public, max-age=31536000, immutable     main.4f9a1c.js     (the name changes with the content)
Cache-Control: no-cache                                index.html         (always ask whether it is new)
```
With these two headers, CloudFront in front of S3 is the usual way to serve an Angular or React app: files come from a city near the user, and a new release is visible at once. It also helps with an API that is not cached, since the TLS handshake happens nearby. Global Accelerator works below HTTP, for games, voice or fixed addresses. "After the release, users see the old page" is nearly always `index.html` in a cache.

### WAF, Shield, GuardDuty, Inspector, Macie?
```text
before the application   WAF: SQL injection, bots, 2,000 requests per 5 minutes and address
                         Shield: floods of traffic (Standard is free and always on)
in the account           GuardDuty: "this key is suddenly being used from another country"
in the software          Inspector: "this image contains a Log4j with a known hole"
in the data              Macie: "there are card numbers in this bucket"
```
You need not know each by heart; know the question each one answers. WAF is a seat belt and no licence to write SQL with `+`. Start new WAF rules in "count" mode and look for a week at whom they would have blocked, or you lock out your own customers. Security Hub collects the findings, and someone must read them: a tool whose mails nobody opens protects no one.

### Does CloudWatch show memory use of an EC2 instance?
```json
{ "metrics": { "metrics_collected": {
    "mem":  { "measurement": ["mem_used_percent"] },
    "disk": { "measurement": ["used_percent"], "resources": ["/"] } } } }
```
AWS sees the machine from outside, like a landlord who reads the electricity meter but does not enter the flat. CPU and network can be seen that way, memory and a full disk cannot. A full disk is one of the most common silent failures, so this small file is worth it. For Java, the used memory of the machine says little; look at heap and garbage collection through Micrometer. With ECS and Lambda, memory is reported without an agent.

### CloudFormation vs CDK vs Terraform?
```java
// not run: AWS CDK in Java
public class ShopStack extends Stack {
    public ShopStack(Construct scope, String id) {
        super(scope, id);
        var queue = Queue.Builder.create(this, "Orders").visibilityTimeout(Duration.seconds(60)).build();
        var worker = Function.Builder.create(this, "Worker").runtime(Runtime.JAVA_21).handler("shop.Handler::handleRequest").code(Code.fromAsset("target/shop.jar")).build();
        queue.grantConsumeMessages(worker);        // writes the smallest possible policy
        worker.addEventSource(new SqsEventSource(queue));
    }
}
```
For a Java team the CDK feels at home: types, loops, unit tests; `cdk diff` shows what would change. It produces CloudFormation. Terraform (or its open offshoot OpenTofu) is the choice when other clouds or services such as GitHub are to be managed too; it keeps a *state file*, which must be shared, locked and protected. More important than the tool: no changes by hand in the console, or the code no longer tells the truth ("drift").

### Elastic Beanstalk?
```bash
eb init shop --platform corretto-21 --region eu-central-1
eb create shop-test
eb deploy
```
It is a wrapper: afterwards you find ordinary EC2 machines, a load balancer and an Auto Scaling group in your account, and you pay only for those. Good for one person with one application. It becomes tiresome when you want something it does not foresee. Keep the database outside, or it is deleted with the environment. If a company uses it, that is no shame; say how you would move to ECS step by step.

### What does Cognito do?
```yaml
spring.security.oauth2.resourceserver.jwt.issuer-uri: https://cognito-idp.eu-central-1.amazonaws.com/eu-central-1_AbCdEf123
```
This one line is all that Spring needs to check the tokens of a user pool: it fetches the public keys and checks signature, issuer and expiry. Groups arrive in the claim `cognito:groups`; map them to roles yourself. The access token from Cognito has no `aud`, so check `client_id` instead. Identity pools are a different thing: they let a mobile app speak to S3 directly with temporary keys. Passwords cannot be exported later, so think about a change of provider early.

### RTO vs RPO?
```text
last backup 02:00 ────── failure 09:30 ────── running again 11:00
        └── RPO: 7.5 hours of data lost ──┘└── RTO: 1.5 hours down ──┘
```
Two different questions to the business: "How long can you do without it?" and "How much work can you type in again?" They cost differently. A smaller RPO needs more frequent copies or replication, and a smaller RTO needs machines that are already running. For a shop, 15 minutes down may be all right, but lost orders are not. Write the numbers down **before** you choose the technology, and measure them in a rehearsal.

### Four disaster recovery strategies?
| Strategy | In the second region | Back in | Cost |
|---|---|---|---|
| Backup and restore | Only copies | Hours | Very low |
| Pilot light | Database copy; the rest is switched off | Tens of minutes | Low |
| Warm standby | Everything, small | Minutes | Medium |
| Active-active | Everything, full size, with traffic | Almost at once | Double and more |

Several zones protect against the failure of a building; this table is about losing a whole region. Active-active is hard because of the data: two places may change the same row. Most companies are well served by the first two, if the infrastructure is in code and can be built in the other region in an hour. Do not forget the small things there: certificates, limits of the account, secrets, images.

### How do you see who used the load balancer?
```sql
-- Athena, over the access logs in S3
SELECT client_ip, count(*) AS calls, sum(CASE WHEN elb_status_code >= 500 THEN 1 ELSE 0 END) AS errors
FROM alb_logs WHERE day = '2026/12/24' GROUP BY client_ip ORDER BY calls DESC LIMIT 20;
```
Each line holds the time, address, path, status, and three durations: waiting for a target, the target's work, the answer. With this you can prove whether the ALB or the application was slow. The logs are off by default, so turn them on before you need them. They arrive some minutes late, and AWS calls them "best effort", so do not write bills from them. IP addresses are personal data: set a time for deletion.

### How do you manage many AWS accounts?
```json
{ "Version": "2012-10-17", "Statement": [ {
    "Sid": "OnlyEurope", "Effect": "Deny", "NotAction": ["iam:*", "organizations:*", "route53:*", "cloudfront:*", "support:*"], "Resource": "*",
    "Condition": { "StringNotEquals": { "aws:RequestedRegion": ["eu-central-1", "eu-west-1"] } } } ] }
```
A service control policy like this holds even for the administrator of the account. It gives no rights; it only draws the outer fence. Why separate accounts? A mistake in test cannot touch production, each team sees its own costs, and limits are not shared. An account is the strongest wall AWS has. Control Tower sets up the basics: one account for logs, one for security, and login through IAM Identity Center with temporary rights.
