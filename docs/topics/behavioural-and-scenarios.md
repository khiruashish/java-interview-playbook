# Scenario and behavioural questions

Use **STAR**: Situation, Task, Action (what *you* did), Result with a number. Prepare five stories; most questions fit one of them. Write your own: an interviewer will ask for detail.

| Story to prepare | Questions it answers |
|---|---|
| A production incident | "Recent production issue?", "How do you troubleshoot?" |
| A performance fix | "Biggest challenge?", "How did you optimise?" |
| A design decision and its trade-off | "Explain your architecture", "Why Kafka?" |
| A disagreement or missed deadline | "Conflict?", "What if you cannot fix it in time?" |
| Something you learned quickly | "New technology?", "What would you do differently?" |

### Introduce yourself (90 seconds)

Role and years, then current project and what it does for users, your part and stack, one result with a number, and why this job.

### How do you handle a critical production issue?

1. **Assess** the impact and tell people early.
2. **Restore first**: roll back, switch off the feature flag, fail over. Find the root cause later.
3. **Diagnose**: what changed? Check deployments, then dashboards, logs and traces.
4. **Fix, verify, watch.**
5. **Write a blameless review** with actions: a test, an alert, a runbook.

### You cannot fix it within the agreed time. What do you tell the client?

Before the deadline: what is affected, what you know, the workaround, when the next update comes. Give a range, not a promise you cannot keep, and escalate early.

### It happens only rarely in production. How do you find it?

Correlate by time, user, instance and data. Add targeted logging with trace ids, alert on the symptom, and capture a thread or heap dump when it happens. Suspect races, time zones, connection-pool exhaustion and unusual data.

### The application hangs. What do you check?

Take three thread dumps ten seconds apart with `jcmd <pid> Thread.print`. The same stack in all three shows the blockage: a deadlock, a full connection pool, or a remote call without a timeout. Then look at GC and CPU.

### How do you check your code before release?

Unit and integration tests, code review, SonarQube, dependency scanning, a deployment to a test environment, then watching metrics after release.

### Agile ceremonies?

Planning, daily stand-up, review (show the work), retrospective (improve the process), and backlog refinement. Story points compare relative effort; they are not hours.

**Good questions to ask them**
How do you deploy, and how often? What does on-call look like? What would success look like in the first three months? What is the hardest technical problem right now?
