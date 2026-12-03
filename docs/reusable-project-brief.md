# Reusable project and feature brief

Copy this brief into the next project. Fill in the project record during ideation, then copy the feature record once per user-visible operation or autonomous job. Mark an unknown as **open** and give it an owner. Keep observed results empty until someone runs the check.

## Project record

| Decision | Fill in for this project |
| --- | --- |
| User and job | [Actor, setting, current workflow, pain point and one task they would delegate] |
| Candidate ideas | [Compare domain fit, core security property, feasibility and observable evidence. Explain the trade-off behind the selection.] |
| Smallest useful release | [One end-to-end outcome, required features, excluded work and representative synthetic fixture] |
| Trust and authority | [Data classes, actors, roles, tenant or ownership boundary, who may approve consequences] |
| Autonomy | [Trigger, steps the system may finish alone, human decision point, allowed tools, stop authority] |
| Evaluation | [Current baseline, measurable target, conditions, fixtures with expected outcomes and likely failure modes] |
| Operation and delivery | [Local and hosted choices, budget, deadline source, owner, submission formats and evidence location] |
| Open choices | [Question, owner, downstream decision affected and decision date when answered] |

For a revised specification, record the source edition, requirement ID, exact user story, current implementation, evidence, approved exception, owner and next release gate. For migration and audit proofs, identify the first covered event and custody of independent checkpoints. Demonstrate alteration, rollback and recovery on isolated data.

## From idea to evidence

| Stage | Work product and review question |
| --- | --- |
| 1. Select | Compare the permitted ideas. Record which user gains what value, why security matters to that job and how a reviewer could observe it. |
| 2. Specify | Write the user journey, role/action matrix, contract, sample input and expected output. Verify success and failure behavior with the owner. |
| 3. Design | Draw components, trust boundaries and data flow. Name the algorithm and data structure for each critical step. Explain the invariant, cost at expected volume, failure mode and one alternative. Record deployment, secrets, recovery and operational costs. |
| 4. Model threats | For each critical asset record actor, entry point, misuse, impact, enforcing control, negative test and residual risk. Select applicable OWASP API guidance and NIST secure development practices. Add OWASP guidance for LLM applications when a model participates. Link the exact guidance to a design or test decision. |
| 5. Build and observe | Deliver one small vertical slice. Use synthetic inputs, scoped permissions, trace IDs, durable outcomes and the controls below. For an optional AI feature, identify its name, implementation route and permitted effect. |
| 6. Evaluate | Execute the normal journey and failure matrix. Inspect responses, database state, user recovery and redacted traces. Record the revision, fixture version, command and observed outcomes for another person to repeat. |
| 7. Deliver and defend | Reproduce the result from a clean setup. Link the README, code, synthetic data, actual traces, tests, demo, presentation and reflection as required. Explain one design trade-off, one failed case, its recovery, and one remaining limitation. |

## Feature record

| Field | Fill in once per feature |
| --- | --- |
| Feature and owner | [Name, person responsible, stage and requirement it satisfies] |
| User journey and contract | [Actor, preconditions, trigger, sample input, success output, observable side effects] |
| Implementation choice | [Files and consumers, algorithm, data structure, size limit, complexity or expected cost] |
| Security property | [What must hold, who may do what, how identity and scope are checked, where the check runs] |
| Failure and recovery | [Error response, persistent state, safe retry or manual recovery, user-facing empty state] |
| Observability | [Correlation ID, events, access to logs, redaction, retention and evidence location] |
| Acceptance | [Measurable criterion, fixtures, expected state, test owner and link to actual run when available] |

For a **delegated job**, also record its allowed reads and writes, forbidden effects, trigger, action budget, time limit and human handoff. Specify the live view, authorized stop action, fate of queued and in-flight work, last committed effect, restart rules and evidence of cancellation. Count actual unattended steps and interventions from a trace. Compare the work and elapsed time against a defined manual baseline.

For a **named AI feature**, record the rule-based baseline or API-integrated route, example input/output, uncertainty handling and evaluation labels. If it calls a model, document allowed input fields, data disclosure, server-side output checks, tool permissions, timeout/cost cap and fallback. Treat instructions inside untrusted input as data. If omitted, record why.

### Test record

Use one row per scenario. Run permission checks with synthetic identities and check effects through the same interface a deployed user or worker would use. In the evidence record, preserve failed attempts and their resolution.

| Scenario and precondition | Trigger or fixture | Expected response and durable state | Observed outcome and recovery | Evidence and revision |
| --- | --- | --- | --- | --- |
| Authorized normal task | [Input] | [User result and stored effect] | [After run] | [Link] |
| Empty state | [Valid scope with no items] | [Unambiguous empty outcome] | | |
| Unexpected input or unusual action order | [Missing field, wrong type, out-of-order action] | [Bounded error and safe state] | | |
| Failed or ambiguous request | [Dependency timeout or response lost after commit] | [Visible status and safe retry] | | |
| Access outside permitted scope | [Different synthetic owner or role] | [Denied, protected fields undisclosed, state intact] | | |
| Duplicate or concurrent work | [Replay or simultaneous requests] | [Defined number of effects and consistent state] | | |
| Overload or delayed dependency | [Bounded stress fixture] | [Limit enforced and recovery observable] | | |
| Autonomous work interrupted, if applicable | [Stop with active and queued work] | [Cancellation outcome and final durable state] | | |
| Domain-specific misuse | [Unusual but plausible workflow discovered during review] | [Specific invariant and user recovery] | | |

### AI-use and authorship record

| Date / revision | Assistance and artifact | Owner's personal work | Check personally run and result | Limitation or correction |
| --- | --- | --- | --- | --- |
| [When] | [Tool, task and draft or code it produced] | [Decision, implementation or revision actually performed] | [Command, inspected output or evidence link] | [What was wrong or remains uncertain] |

**File context** — Depends on the new project's brief and submission requirements. Serves project owners and contributors planning and evaluating a feature.
