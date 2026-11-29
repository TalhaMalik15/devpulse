# Checklist tracker: every bullet, mapped to a milestone

Generated from `docs/ENGINEERING_CHECKLIST.md` so that no bullet can be skipped: every bullet in the checklist appears below exactly once, under the milestone that delivers it, with its line number (`L123`) in the checklist.

**How status works.** Each milestone starts with an audit of its own bullets against the code. A bullet is ticked only with evidence (a test, a file, a screenshot, or a doc), never on intent. Bullets tagged **(you)** are ones only you can do honestly, such as creating GitHub Issues, recording the demo video, or writing your engineering notes in your own words; I prepare everything around them.

Bullets mapped: **940**. Milestones 1 to 4 were built before this checklist existed, so their work is credited during each audit rather than assumed.


## Milestone 5: Foundation: requirements, architecture docs, Gradle, tooling, repo templates

**Evidence (2026-11-28):** `docs/requirements.md` (problem, users, journeys, FR/NFR), `docs/metrics.md` (every metric, human review, bots, renames and deletions, stale data, GitHub outages, sync failures), `docs/architecture/` (system design and request flow, ER diagrams, API list, sync flow; all Mermaid diagrams render), `ROADMAP.md` (milestones), `README.md`, `AGENTS.md`, `docs/decisions/` (ADR template with all seven fields, ADRs 001 to 011), `.github/` templates, `.gitignore`. Languages: Java, TypeScript, SQL, HTML, CSS, JSON and YAML are all in the repository; Bash arrives with the Dockerfile and CI in Milestone 6. Gradle is in place but its bullet in Phase 2 is credited only after `gradlew test` passes on your machine.


**Phase 0. Project planning and engineering discipline** (L9)

- [x] Define DevPulse's primary problem: measuring GitHub pull request review performance. `L13`
- [x] Define the target users: engineering teams, maintainers, technical leads. `L14`
- [x] Define the main user journeys: `L15`
  - [x] Add a public GitHub repository. `L16`
  - [x] View repository health. `L17`
  - [x] Inspect pending pull requests. `L18`
  - [x] Analyze review latency. `L19`
  - [x] View historical trends. `L20`
  - [x] Remove a tracked repository. `L21`
- [x] Write functional requirements. `L22`
- [x] Write non-functional requirements: `L23`
  - [x] Reliability. `L24`
  - [x] Performance. `L25`
  - [x] Security. `L26`
  - [x] Maintainability. `L27`
  - [x] Data accuracy. `L28`
  - [x] Availability. `L29`
- [x] Define the exact meaning of every metric. `L30`
- [x] Define what constitutes a human review. `L31`
- [x] Define how bots are identified. `L32`
- [x] Define how deleted or renamed repositories are handled. `L33`
- [x] Define how stale data is displayed. `L34`
- [x] Define what happens when GitHub is unavailable. `L35`
- [x] Define what happens when a synchronization job fails. `L36`
- [x] Establish an initial system architecture. `L37`
- [x] Draw a database ER diagram. `L38`
- [x] Draw a request-flow diagram. `L39`
- [x] Create a list of API endpoints. `L40`
- [x] Create a list of implementation milestones. `L41`
- [ ] Create GitHub Issues for individual tasks. **(you)** `L42`
- [ ] Create a project board with Backlog, Ready, In Progress, Review, and Done. **(you)** `L43`
- [x] Create a `README.md` with the project description and initial architecture. `L44`
- [x] Create an `AGENTS.md` or equivalent development guidance file documenting project conventions, build commands, testing rules, and architectural boundaries. `L45`
- [x] Create an ADR directory for documenting major engineering decisions. `L46`

**Phase 1. Development environment and tooling** (L50)


**Phase 1. Development environment and tooling / Programming languages** (L54)

- [x] Java 21 or newer LTS version. `L56`
- [x] TypeScript. `L57`
- [x] SQL. `L58`
- [x] HTML5. `L59`
- [x] CSS3. `L60`
- [ ] Basic Bash/Linux commands. `L61`
- [x] JSON. `L62`
- [x] YAML. `L63`

**Phase 1. Development environment and tooling / Development tools** (L65)

- [ ] IntelliJ IDEA. **(you)** `L67`
- [ ] Visual Studio Code. **(you)** `L68`
- [ ] Git. **(you)** `L69`
- [ ] GitHub. **(you)** `L70`
- [ ] Gradle. **(you)** `L71`
- [ ] Docker. **(you)** `L72`
- [ ] Docker Compose. **(you)** `L73`
- [ ] PostgreSQL. **(you)** `L74`
- [ ] Postman or Bruno. **(you)** `L75`
- [ ] DBeaver. **(you)** `L76`
- [ ] Chrome DevTools. `L77`

**Phase 1. Development environment and tooling / Git configuration** (L79)

- [x] Initialize a Git repository. `L81`
- [x] Configure `.gitignore`. `L82`
- [x] Exclude build directories. `L83`
- [x] Exclude IDE-specific files where appropriate. `L84`
- [ ] Exclude `.env` files. **(you)** `L85`
- [ ] Never commit API tokens. **(you)** `L86`
- [ ] Create a `main` branch. **(you)** `L87`
- [ ] Create feature branches. **(you)** `L88`
- [ ] Use descriptive commit messages. **(you)** `L89`
- [ ] Keep commits focused on one logical change. **(you)** `L90`
- [ ] Avoid committing broken code to `main`. **(you)** `L91`
- [ ] Use pull requests even when working independently. **(you)** `L92`
- [ ] Review your own pull requests before merging. **(you)** `L93`
- [ ] Include test results in pull request descriptions. **(you)** `L94`

**Phase 14. Professional documentation / Architecture Decision Records** (L1254)

- [x] The problem. `L1258`
- [x] The decision. `L1259`
- [x] Alternatives considered. `L1260`
- [x] Why the chosen approach was appropriate. `L1261`
- [x] Disadvantages. `L1262`
- [x] Consequences. `L1263`
- [x] Circumstances under which you might reconsider it. `L1264`

**Phase 15. Make the development history authentic / Your pull request template** (L1296)

- [x] What changed? `L1302`
- [x] Why was the change necessary? `L1303`
- [x] How was it implemented? `L1304`
- [x] What alternatives were considered? `L1305`
- [x] How was it tested? `L1306`
- [x] Are there database migration changes? `L1307`
- [x] Are there API changes? `L1308`
- [x] Are there security implications? `L1309`
- [x] Are there screenshots if the UI changed? `L1310`

**Phase 15. Make the development history authentic / Issue templates** (L1312)

- [x] Bug reports. `L1316`
- [x] Feature requests. `L1317`
- [x] Engineering improvements. `L1318`

## Milestone 6: Quality gates: Testcontainers, E2E, static analysis, Docker, CI

**Evidence so far (2026-11-29):** unit-test bullets: the 195 passing backend tests (bots, authors, median, P90, ages, empty and null data, boundaries, exceptions, cache expiry) and 64 frontend tests; Checkstyle 14.4.0 run clean on all Java code; ESLint, Prettier and `tsc` clean; SonarCloud and SpotBugs assessed and deferred in ADR 012; dependencies reviewed (every backend and frontend dependency is used). **First CI run on PR #2 (2026-11-29): all 8 checks green** (backend + integration tests on PostgreSQL 17, frontend, end-to-end, Docker build/startup/restart/persistence, dependency review, CodeQL for Java and TypeScript, code scanning), so the integration, end-to-end, Docker and CI bullets are ticked. Branch protection: ruleset "protect main" active on `main` (pull request required, 6 required CI checks, force pushes blocked, no bypass), 2026-11-29. Still open by design: retry policies (Milestone 8), table sorting (Milestone 12), PR classification and every analytics calculation (Milestone 9), and the dead-code, duplication and abstraction review (Milestone 17).


**Phase 10. Testing and quality assurance** (L887)


**Phase 10. Testing and quality assurance / Unit testing** (L891)

- [ ] Test every major analytics calculation. `L895`
- [x] Test repository validation. `L896`
- [ ] Test PR classification. `L897`
- [x] Test bot exclusion. `L898`
- [x] Test author exclusion. `L899`
- [x] Test median calculations. `L900`
- [x] Test P90 calculations. `L901`
- [x] Test date calculations. `L902`
- [x] Test empty collections. `L903`
- [x] Test null values. `L904`
- [x] Test boundary conditions. `L905`
- [x] Test exception handling. `L906`
- [x] Test cache expiration logic. `L907`
- [ ] Test retry policies. `L908`

**Phase 10. Testing and quality assurance / Integration testing** (L910)

- [x] Test Spring controllers. `L912`
- [ ] Test service-to-repository interaction. `L913`
- [x] Test database persistence. `L914`
- [x] Test entity relationships. `L915`
- [ ] Test transactions. `L916`
- [x] Test migrations. `L917`
- [x] Test repository deletion. `L918`
- [x] Test duplicate prevention. `L919`
- [x] Test snapshot persistence. `L920`
- [x] Test concurrent updates. `L921`

**Phase 10. Testing and quality assurance / Testcontainers** (L923)

- [x] Start PostgreSQL using Testcontainers. `L925`
- [x] Run integration tests against actual PostgreSQL. `L926`
- [x] Test Flyway migrations. `L927`
- [x] Test SQL queries. `L928`
- [x] Test constraints and indexes. `L929`
- [x] Ensure test data is isolated. `L930`
- [x] Clean up test resources. `L931`

**Phase 10. Testing and quality assurance / GitHub API testing** (L933)

- [x] Successful API response. `L937`
- [x] Empty response. `L938`
- [x] Invalid JSON. `L939`
- [x] 401 unauthorized. `L940`
- [x] 403 forbidden. `L941`
- [x] 404 not found. `L942`
- [x] 429 too many requests. `L943`
- [x] 500 server error. `L944`
- [x] Request timeout. `L945`
- [x] Multiple pagination pages. `L946`
- [x] Repository rename. `L947`
- [x] Deleted repository. `L948`
- [x] Rate-limit exhaustion. `L949`
- [ ] Retry exhaustion. `L950`

**Phase 10. Testing and quality assurance / Frontend testing** (L952)

- [x] Component rendering tests. `L954`
- [x] Button interaction tests. `L955`
- [x] Form validation tests. `L956`
- [ ] Loading-state tests. `L957`
- [x] Error-state tests. `L958`
- [x] Dashboard rendering tests. `L959`
- [x] Chart rendering tests. `L960`
- [ ] Table sorting tests. `L961`
- [x] Repository addition tests. `L962`
- [x] Repository removal confirmation tests. `L963`

**Phase 10. Testing and quality assurance / End-to-end testing** (L967)

- [x] Open DevPulse. `L971`
- [x] Add `react/react`. `L972`
- [x] Verify repository validation. `L973`
- [x] Load dashboard. `L974`
- [x] Inspect review statistics. `L975`
- [x] Open a pending PR. `L976`
- [x] View historical trends. `L977`
- [x] Trigger synchronization. `L978`
- [ ] Confirm data freshness updates. `L979`
- [x] Remove repository. `L980`
- [x] Verify deletion behavior. `L981`

**Phase 10. Testing and quality assurance / Code quality** (L983)

- [x] Configure Checkstyle or another Java style checker. `L985`
- [x] Configure ESLint. `L986`
- [x] Configure Prettier. `L987`
- [x] Run formatting checks. `L988`
- [x] Run static analysis. `L989`
- [x] Use SonarQube or SonarCloud if useful. `L990`
- [x] Check for unused dependencies. `L991`
- [x] Remove unused imports. `L992`
- [ ] Remove dead code. `L993`
- [x] Avoid unnecessarily long methods. `L994`
- [x] Avoid massive classes. `L995`
- [ ] Avoid duplicated logic. `L996`
- [ ] Avoid unnecessary abstractions. `L997`
- [x] Review naming conventions. `L998`
- [ ] Document complex business logic. `L999`
- [x] Fix warnings rather than suppressing them indiscriminately. `L1000`

**Phase 11. DevOps and CI/CD** (L1004)


**Phase 11. DevOps and CI/CD / Docker** (L1006)

- [x] Write a backend Dockerfile. `L1008`
- [x] Write a frontend Dockerfile if deploying the frontend separately. `L1009`
- [x] Use multi-stage builds. `L1010`
- [x] Use appropriate production base images. `L1011`
- [x] Avoid running containers as root. `L1012`
- [x] Configure container environment variables. `L1013`
- [x] Add health checks. `L1014`
- [x] Configure persistent database storage. `L1015`
- [x] Configure container networking. `L1016`
- [x] Add Docker Compose. `L1017`
- [x] Verify a clean startup. `L1018`
- [x] Verify application recovery after restart. `L1019`
- [x] Verify database persistence after restart. `L1020`

**Phase 11. DevOps and CI/CD / GitHub Actions** (L1022)

- [x] Backend compilation. `L1030`
- [x] Backend unit tests. `L1031`
- [x] Backend integration tests. `L1032`
- [x] Frontend build. `L1033`
- [x] Frontend tests. `L1034`
- [x] Linting. `L1035`
- [x] Formatting verification. `L1036`
- [x] Dependency checks. `L1037`
- [x] Docker image build. `L1038`
- [x] Pull request validation. `L1039`

**Phase 11. DevOps and CI/CD / CI rules** (L1041)

- [x] Run workflows on pull requests. `L1043`
- [x] Run workflows on pushes to `main`. `L1044`
- [x] Require successful checks before merging. `L1045`
- [x] Protect the main branch. `L1046`
- [x] Avoid exposing secrets to untrusted pull request code. `L1047`
- [x] Cache dependencies appropriately. `L1048`
- [x] Fail builds when tests fail. `L1049`
- [x] Keep build logs understandable. `L1050`

## Milestone 7: Backend architecture and database

**Evidence (2026-11-29, CI green on test branch `wip/claude-m7`):** migration `V4__github_identity_reviews_and_sync_details.sql` (every table and column in the checklist's data model, constraints, indexes), tested on a fresh database and on an existing one with data (`MigrationUpgradePostgresTest`); JPA entities `TrackedRepositoryEntity` (with `@Version`, tested in `TrackedRepositoryStoreTest.updateBasedOnAStaleReadIsRejected`) and `ReviewEntity` with Spring Data repositories; validated `@ConfigurationProperties` records and `dev`/`prod` profiles (ADR 015); Bean Validation on request parameters; transaction boundaries in `RepositorySyncer`; `docs/architecture/database-design.md` (identity, deletion, retention, transactions, isolation, normalisation) and `query-plans.md` (`EXPLAIN ANALYZE`). Java fundamentals, where each appears: classes, encapsulation and composition (`RepositorySyncer`, entities with intention-revealing methods), inheritance (the `GitHubApiException` family), interfaces and polymorphism (`TrackedRepositoryStore` with JPA and in-memory implementations), generics (`TtlCache<T>`, `PagedResult<T>`), collections, maps, streams, lambdas and functional interfaces (`UnaryOperator`, `RowMapper`, transaction callbacks), `Optional`, records, enums (`PullRequestState`, `ReviewState`, `ErrorCategory`), custom exceptions, `java.time`, immutability (records), `Comparator` (first-review tie-break), concurrency (`AtomicBoolean` sync lock, `synchronized` tracking lock, an `ExecutorService` in the concurrency test). `BigDecimal` is deliberately not used: DevPulse has no decimal amounts (durations are whole seconds). **Still open, where they fit naturally rather than forced:** abstract classes, sets and queues (`HashSet`, queues), joins, `HAVING`, CTEs and window functions (Milestone 9's analytics queries), awaiting-additional-review (Milestone 9), and full pagination (Milestone 11).


**Phase 2. Backend architecture and Java implementation** (L120)


**Phase 2. Backend architecture and Java implementation / Java fundamentals to demonstrate** (L122)

- [x] Classes and objects. `L124`
- [x] Encapsulation. `L125`
- [x] Inheritance where appropriate. `L126`
- [x] Polymorphism. `L127`
- [x] Interfaces. `L128`
- [ ] Abstract classes. `L129`
- [x] Composition. `L130`
- [x] Generics. `L131`
- [x] Collections. `L132`
- [ ] Lists, maps, sets, queues. `L133`
- [ ] HashMap and HashSet. `L134`
- [x] Streams. `L135`
- [x] Lambda expressions. `L136`
- [x] Functional interfaces. `L137`
- [x] Optional. `L138`
- [x] Records. `L139`
- [x] Enums. `L140`
- [x] Exception handling. `L141`
- [x] Custom exceptions. `L142`
- [x] Date and time API. `L143`
- [x] BigDecimal where appropriate. `L144`
- [x] Immutability. `L145`
- [x] Comparable and Comparator. `L146`
- [x] Concurrency fundamentals. `L147`
- [x] Thread safety. `L148`
- [x] Executors. `L149`
- [x] Synchronization. `L150`

**Phase 2. Backend architecture and Java implementation / Spring Boot** (L152)

- [x] Initialize a Spring Boot application. `L154`
- [x] Configure Gradle. `L155`
- [x] Understand dependency injection. `L156`
- [x] Use constructor injection. `L157`
- [x] Understand inversion of control. `L158`
- [x] Create REST controllers. `L159`
- [x] Create service classes. `L160`
- [x] Create repository interfaces. `L161`
- [x] Create DTOs. `L162`
- [x] Create entity classes. `L163`
- [x] Configure application properties. `L164`
- [x] Use Spring profiles. `L165`
- [x] Separate development and production configurations. `L166`
- [x] Implement configuration properties. `L167`
- [x] Use Jakarta Bean Validation. `L168`
- [x] Implement global exception handling. `L169`
- [x] Use `@ControllerAdvice`. `L170`
- [x] Use `@Transactional` appropriately. `L171`
- [x] Understand transaction boundaries. `L172`
- [x] Implement scheduled jobs. `L173`
- [x] Configure HTTP clients. `L174`
- [x] Implement logging. `L175`

**Phase 2. Backend architecture and Java implementation / Suggested backend structure** (L177)


**Phase 3. Database engineering** (L211)


**Phase 3. Database engineering / Database concepts** (L217)

- [x] Relational database design. `L219`
- [x] Primary keys. `L220`
- [x] Foreign keys. `L221`
- [x] Unique constraints. `L222`
- [x] Not-null constraints. `L223`
- [x] Check constraints. `L224`
- [x] One-to-many relationships. `L225`
- [x] Many-to-one relationships. `L226`
- [x] Database normalization. `L227`
- [x] Indexes. `L228`
- [x] Composite indexes. `L229`
- [ ] SQL joins. `L230`
- [x] GROUP BY. `L231`
- [ ] HAVING. `L232`
- [x] Aggregate functions. `L233`
- [x] Subqueries. `L234`
- [ ] Common Table Expressions. `L235`
- [ ] Window functions. `L236`
- [x] Transactions. `L237`
- [x] Isolation levels. `L238`
- [x] Query optimization. `L239`
- [x] EXPLAIN ANALYZE. `L240`

**Phase 3. Database engineering / Tables to implement** (L242)

- [x] Repository ID. `L246`
- [x] GitHub repository ID. `L247`
- [x] Owner. `L248`
- [x] Repository name. `L249`
- [x] Full repository name. `L250`
- [x] Repository URL. `L251`
- [x] Default branch. `L252`
- [x] Visibility. `L253`
- [x] Tracking creation timestamp. `L254`
- [x] Last successful synchronization timestamp. `L255`
- [x] Last synchronization status. `L256`
- [x] Internal PR ID. `L260`
- [x] GitHub PR ID. `L261`
- [x] Repository ID. `L262`
- [x] PR number. `L263`
- [x] Title. `L264`
- [x] Author login. `L265`
- [x] Creation timestamp. `L266`
- [x] Update timestamp. `L267`
- [x] Merge timestamp. `L268`
- [x] Closed timestamp. `L269`
- [x] Current state. `L270`
- [x] PR URL. `L271`
- [x] First human review timestamp. `L272`
- [x] Last synchronized timestamp. `L273`
- [x] Review ID. `L277`
- [x] GitHub review ID. `L278`
- [x] PR ID. `L279`
- [x] Reviewer login. `L280`
- [x] Reviewer association. `L281`
- [x] Review state. `L282`
- [x] Submitted timestamp. `L283`
- [x] Whether reviewer is a bot. `L284`
- [x] Whether reviewer is the PR author. `L285`
- [x] Snapshot ID. `L289`
- [x] Repository ID. `L290`
- [x] Snapshot timestamp. `L291`
- [x] Total open PRs. `L292`
- [x] PRs awaiting first review. `L293`
- [ ] PRs awaiting additional review. `L294`
- [x] Median review latency. `L295`
- [x] P90 review latency. `L296`
- [x] Oldest pending PR age. `L297`
- [x] Stale PR count. `L298`
- [x] Synchronization success indicator. `L299`
- [x] Sync ID. `L303`
- [x] Repository ID. `L304`
- [x] Start timestamp. `L305`
- [x] Completion timestamp. `L306`
- [x] Duration. `L307`
- [x] Sync status. `L308`
- [x] Number of PRs processed. `L309`
- [x] Number of reviews processed. `L310`
- [x] Error category. `L311`
- [x] Retry count. `L312`

**Phase 3. Database engineering / Database quality** (L314)

- [x] Use Flyway for version-controlled migrations. `L316`
- [x] Never rely on Hibernate automatically creating production tables. `L317`
- [x] Add foreign keys. `L318`
- [x] Add unique constraints on GitHub IDs. `L319`
- [x] Prevent duplicate snapshots for the same repository and snapshot interval. `L320`
- [x] Add indexes for frequently queried columns. `L321`
- [x] Index repository IDs and timestamps. `L322`
- [x] Use appropriate timestamp types. `L323`
- [x] Store timestamps in UTC. `L324`
- [x] Use database transactions for related updates. `L325`
- [x] Avoid storing redundant information without justification. `L326`
- [x] Avoid N+1 queries. `L327`
- [ ] Implement database pagination. `L328`
- [x] Define a data-retention policy. `L329`
- [x] Document how deleting a repository affects associated records. `L330`
- [x] Test migrations against a clean database. `L331`
- [x] Test migrations against an existing database. `L332`

**Phase 3. Database engineering / Additional engineering detail** (L334)

- [x] Use database-generated IDs for internal entities. `L336`
- [x] Preserve GitHub's original IDs separately. `L337`
- [x] Handle repository renames without changing the internal repository identity. `L338`
- [x] Use optimistic locking where concurrent updates could conflict. `L339`
- [x] Define unique indexes that prevent duplicate PR records. `L340`
- [x] Avoid deleting records accidentally when a sync returns incomplete data. `L341`
- [x] Ensure a failed sync cannot leave partially updated analytics. `L342`

## Milestone 8: GitHub integration hardening


**Phase 4. GitHub API integration** (L344)


**Phase 4. GitHub API integration / GitHub API fundamentals** (L348)

- [ ] Understand REST API principles. `L350`
- [ ] Understand HTTP methods. `L351`
- [ ] Understand HTTP status codes. `L352`
- [ ] Understand request headers. `L353`
- [ ] Understand response headers. `L354`
- [ ] Understand JSON serialization. `L355`
- [ ] Understand pagination. `L356`
- [ ] Understand authentication. `L357`
- [ ] Understand rate limits. `L358`
- [ ] Understand API versioning. `L359`
- [ ] Understand timeouts. `L360`
- [ ] Understand retries. `L361`
- [ ] Understand idempotency. `L362`

**Phase 4. GitHub API integration / GitHub integration** (L364)

- [ ] Create a GitHub API client. `L366`
- [ ] Configure authentication through environment variables. `L367`
- [ ] Validate repository existence. `L368`
- [ ] Retrieve repository metadata. `L369`
- [ ] Retrieve open pull requests. `L370`
- [ ] Retrieve closed pull requests when needed. `L371`
- [ ] Retrieve pull request reviews. `L372`
- [ ] Retrieve individual pull request details. `L373`
- [ ] Retrieve review submission timestamps. `L374`
- [ ] Retrieve author information. `L375`
- [ ] Retrieve bot-account information. `L376`
- [ ] Retrieve repository rename information. `L377`
- [ ] Handle repository redirects. `L378`
- [ ] Handle deleted repositories. `L379`
- [ ] Handle private repository responses. `L380`
- [ ] Handle inaccessible repositories. `L381`
- [ ] Handle malformed responses. `L382`
- [ ] Handle missing optional fields. `L383`

**Phase 4. GitHub API integration / Pagination** (L385)

- [ ] Implement pagination for pull requests. `L387`
- [ ] Implement pagination for reviews. `L388`
- [ ] Follow GitHub's pagination links or equivalent documented pagination metadata. `L389`
- [ ] Process every page. `L390`
- [ ] Handle empty pages. `L391`
- [ ] Prevent duplicate records. `L392`
- [ ] Handle interruptions during pagination. `L393`
- [ ] Avoid loading unnecessarily large datasets into memory. `L394`

**Phase 4. GitHub API integration / Rate-limit management** (L396)

- [ ] Read rate-limit response headers. `L398`
- [ ] Track remaining requests. `L399`
- [ ] Track reset timestamps. `L400`
- [ ] Handle HTTP 403 rate-limit responses. `L401`
- [ ] Handle secondary rate limits. `L402`
- [ ] Handle HTTP 429 responses where returned. `L403`
- [ ] Implement exponential backoff. `L404`
- [ ] Add bounded retry attempts. `L405`
- [ ] Add jitter to retries. `L406`
- [ ] Avoid retrying permanent errors. `L407`
- [ ] Avoid simultaneous unnecessary requests. `L408`
- [ ] Log rate-limit events without exposing tokens. `L409`

**Phase 4. GitHub API integration / Error handling** (L411)

- [ ] `RepositoryNotFoundException` `L415`
- [ ] `GitHubRateLimitException` `L416`
- [ ] `GitHubAuthenticationException` `L417`
- [ ] `GitHubUnavailableException` `L418`
- [ ] `GitHubApiException` `L419`
- [ ] `InvalidRepositoryException` `L420`

## Milestone 9: Review analytics engine


**Phase 5. Review analytics engine** (L424)


**Phase 5. Review analytics engine / Review classification** (L430)

- [ ] Identify the PR author. `L432`
- [ ] Identify the reviewer. `L433`
- [ ] Detect bot accounts. `L434`
- [ ] Exclude author self-reviews. `L435`
- [ ] Distinguish submitted reviews from ordinary comments. `L436`
- [ ] Distinguish approved reviews. `L437`
- [ ] Distinguish change-request reviews. `L438`
- [ ] Distinguish commented reviews. `L439`
- [ ] Handle dismissed reviews consistently. `L440`
- [ ] Handle multiple reviews from one reviewer. `L441`
- [ ] Handle multiple reviewers. `L442`
- [ ] Handle reviews submitted at identical timestamps. `L443`
- [ ] Handle reviews submitted before the PR's recorded creation time caused by inconsistent or imported data. `L444`

**Phase 5. Review analytics engine / Review latency calculations** (L446)

- [ ] Calculate first human review latency. `L448`
- [ ] Calculate median latency. `L449`
- [ ] Calculate P90 latency. `L450`
- [ ] Calculate average latency. `L451`
- [ ] Calculate minimum latency. `L452`
- [ ] Calculate maximum latency. `L453`
- [ ] Calculate percentage reviewed within 24 hours. `L454`
- [ ] Calculate percentage reviewed within 48 hours. `L455`
- [ ] Calculate percentage reviewed within a configurable target. `L456`
- [ ] Handle PRs with no reviews. `L457`
- [ ] Handle negative or invalid durations. `L458`
- [ ] Handle empty datasets. `L459`
- [ ] Handle large datasets. `L460`
- [ ] Use consistent percentile methodology. `L461`
- [ ] Document whether percentiles use nearest-rank or interpolation. `L462`

**Phase 5. Review analytics engine / Backlog analytics** (L464)

- [ ] Calculate total open PRs. `L466`
- [ ] Calculate PRs awaiting first review. `L467`
- [ ] Calculate PRs awaiting additional review. `L468`
- [ ] Calculate PRs older than 24 hours. `L469`
- [ ] Calculate PRs older than 48 hours. `L470`
- [ ] Calculate PRs older than seven days. `L471`
- [ ] Calculate oldest pending PR. `L472`
- [ ] Calculate median age of pending PRs. `L473`
- [ ] Calculate backlog growth. `L474`
- [ ] Calculate backlog reduction. `L475`
- [ ] Compare current and previous periods. `L476`

**Phase 5. Review analytics engine / Important statistical decisions** (L478)

- [ ] Separate completed-review latency from pending-review age. `L480`
- [ ] Do not treat unreviewed PRs as if they had zero review latency. `L481`
- [ ] Avoid survivorship bias when presenting review statistics. `L482`
- [ ] Clearly identify the population used in each calculation. `L483`
- [ ] Define what happens when a PR is closed without review. `L484`
- [ ] Define what happens when a PR is reopened. `L485`
- [ ] Define what happens when review history changes. `L486`
- [ ] Avoid comparing periods with insufficient data without warning. `L487`
- [ ] Clearly distinguish missing data from zero. `L488`
- [ ] Show sample sizes alongside statistical metrics. `L489`

**Phase 5. Review analytics engine / Historical trend analysis** (L491)

- [ ] Generate hourly snapshots. `L493`
- [ ] Preserve historical snapshots. `L494`
- [ ] Avoid duplicate snapshots. `L495`
- [ ] Calculate changes over time. `L496`
- [ ] Support 7-day views. `L497`
- [ ] Support 30-day views. `L498`
- [ ] Support 90-day views. `L499`
- [ ] Support custom date ranges. `L500`
- [ ] Display missing-data periods. `L501`
- [ ] Distinguish actual historical observations from reconstructed data. `L502`
- [ ] Document the date on which tracking began. `L503`

**Phase 5. Review analytics engine / Independent analytics tests** (L505)

- [ ] No PRs. `L509`
- [ ] One PR. `L510`
- [ ] Multiple PRs. `L511`
- [ ] All PRs reviewed. `L512`
- [ ] No PRs reviewed. `L513`
- [ ] Only bot reviews. `L514`
- [ ] Author-only reviews. `L515`
- [ ] Multiple reviews on one PR. `L516`
- [ ] Very old PRs. `L517`
- [ ] PRs closed without review. `L518`
- [ ] Reopened PRs. `L519`
- [ ] Missing review timestamps. `L520`
- [ ] Duplicate review events. `L521`
- [ ] Out-of-order events. `L522`

## Milestone 10: Caching, synchronization and reliability


**Phase 6. Caching and synchronization** (L526)


**Phase 6. Caching and synchronization / Caching** (L528)

- [ ] Understand cache-aside architecture. `L530`
- [ ] Implement a five-minute cache. `L531`
- [ ] Define cache keys. `L532`
- [ ] Separate repository metadata caching from PR caching. `L533`
- [ ] Define expiration behavior. `L534`
- [ ] Implement cache invalidation. `L535`
- [ ] Prevent duplicate concurrent cache misses where appropriate. `L536`
- [ ] Handle stale cached responses. `L537`
- [ ] Track cache hits. `L538`
- [ ] Track cache misses. `L539`
- [ ] Track cache expiration. `L540`
- [ ] Display data freshness to the frontend. `L541`
- [ ] Never store sensitive tokens in cached responses. `L542`

**Phase 6. Caching and synchronization / Hourly synchronization** (L546)

- [ ] Implement a scheduled synchronization job. `L548`
- [ ] Retrieve all tracked repositories. `L549`
- [ ] Process repositories independently. `L550`
- [ ] Retrieve fresh GitHub data, bypassing the normal dashboard cache. `L551`
- [ ] Retrieve all relevant PR pages. `L552`
- [ ] Retrieve necessary review information. `L553`
- [ ] Update existing PR records. `L554`
- [ ] Insert new PR records. `L555`
- [ ] Detect changed PR states. `L556`
- [ ] Detect repository renames. `L557`
- [ ] Preserve historical repository identity. `L558`
- [ ] Update first-review timestamps. `L559`
- [ ] Generate repository snapshots. `L560`
- [ ] Write synchronization logs. `L561`
- [ ] Record job duration. `L562`
- [ ] Record failed repositories. `L563`
- [ ] Retry transient failures. `L564`
- [ ] Avoid overlapping jobs. `L565`
- [ ] Handle application restarts. `L566`
- [ ] Handle partial failures. `L567`
- [ ] Avoid saving misleading snapshots after incomplete synchronization. `L568`
- [ ] Implement a manual synchronization endpoint with appropriate rate limiting. `L569`
- [ ] Provide a last-successful-sync timestamp. `L570`

**Phase 6. Caching and synchronization / Concurrency and reliability** (L572)

- [ ] Understand Java concurrency. `L574`
- [ ] Understand thread pools. `L575`
- [ ] Understand scheduled executors. `L576`
- [ ] Protect against duplicate processing. `L577`
- [ ] Use appropriate transaction boundaries. `L578`
- [ ] Consider optimistic locking. `L579`
- [ ] Ensure synchronization is idempotent. `L580`
- [ ] Consider database-backed locking if multiple application instances are deployed. `L581`
- [ ] Implement graceful shutdown. `L582`
- [ ] Ensure an interrupted job can safely run again. `L583`

## Milestone 11: REST API completion and OpenAPI


**Phase 7. REST API development** (L585)


**Phase 7. REST API development / Suggested endpoints** (L589)


**Phase 7. REST API development / API engineering details** (L605)

- [ ] Use correct HTTP methods. `L607`
- [ ] Use appropriate status codes. `L608`
- [ ] Validate all incoming requests. `L609`
- [ ] Validate repository owner and name. `L610`
- [ ] Define consistent response DTOs. `L611`
- [ ] Define consistent error DTOs. `L612`
- [ ] Implement pagination. `L613`
- [ ] Implement sorting. `L614`
- [ ] Implement filtering. `L615`
- [ ] Handle missing resources with 404. `L616`
- [ ] Handle invalid inputs with 400. `L617`
- [ ] Handle rate limits with appropriate 429 responses. `L618`
- [ ] Handle unexpected errors with 500. `L619`
- [ ] Use consistent timestamp formats. `L620`
- [ ] Avoid exposing database entities directly. `L621`
- [ ] Avoid returning unnecessary GitHub response fields. `L622`
- [ ] Document every endpoint. `L623`
- [ ] Implement OpenAPI documentation. `L624`
- [ ] Test endpoints independently. `L625`
- [ ] Avoid returning stack traces. `L626`
- [ ] Avoid ambiguous endpoint naming. `L627`

**Phase 7. REST API development / API quality** (L629)

- [ ] Use request DTOs. `L631`
- [ ] Use response DTOs. `L632`
- [ ] Separate internal models from public contracts. `L633`
- [ ] Handle null values intentionally. `L634`
- [ ] Ensure errors are actionable but don't reveal internals. `L635`
- [ ] Keep response structures consistent. `L636`
- [ ] Add request correlation IDs for debugging. `L637`

## Milestone 12: Frontend rebuild


**Phase 8. Frontend development** (L639)


**Phase 8. Frontend development / Frontend foundations** (L643)

- [ ] React. `L645`
- [ ] TypeScript. `L646`
- [ ] JavaScript ES6+. `L647`
- [ ] HTML5. `L648`
- [ ] CSS3. `L649`
- [ ] React components. `L650`
- [ ] Props. `L651`
- [ ] State. `L652`
- [ ] Hooks. `L653`
- [ ] `useState`. `L654`
- [ ] `useEffect`. `L655`
- [ ] `useMemo`. `L656`
- [ ] `useCallback`. `L657`
- [ ] React Context where appropriate. `L658`
- [ ] Component composition. `L659`
- [ ] Conditional rendering. `L660`
- [ ] Event handling. `L661`
- [ ] Form validation. `L662`
- [ ] Asynchronous JavaScript. `L663`
- [ ] Promises. `L664`
- [ ] `async/await`. `L665`
- [ ] Fetch API. `L666`
- [ ] HTTP error handling. `L667`
- [ ] TypeScript interfaces and types. `L668`
- [ ] Type-safe API responses. `L669`

**Phase 8. Frontend development / Frontend architecture** (L671)


**Phase 8. Frontend development / Design system** (L696)

- [ ] Define a product logo. `L698`
- [ ] Define a consistent color palette. `L699`
- [ ] Define typography. `L700`
- [ ] Define font sizes. `L701`
- [ ] Define spacing scale. `L702`
- [ ] Define border radius. `L703`
- [ ] Define shadows. `L704`
- [ ] Define button styles. `L705`
- [ ] Define input styles. `L706`
- [ ] Define card styles. `L707`
- [ ] Define table styles. `L708`
- [ ] Define modal styles. `L709`
- [ ] Define tooltips. `L710`
- [ ] Define icon conventions. `L711`
- [ ] Create reusable design tokens. `L712`
- [ ] Establish consistent component naming. `L713`
- [ ] Avoid arbitrary CSS values everywhere. `L714`

**Phase 8. Frontend development / Dashboard layout** (L716)

- [ ] Left sidebar. `L722`
- [ ] DevPulse logo. `L723`
- [ ] Tracked repository list. `L724`
- [ ] Add repository button. `L725`
- [ ] Repository search. `L726`
- [ ] Selected repository indicator. `L727`
- [ ] Repository settings. `L728`
- [ ] Main dashboard. `L729`
- [ ] Dashboard header. `L730`
- [ ] Repository name. `L731`
- [ ] GitHub repository link. `L732`
- [ ] Last synchronized timestamp. `L733`
- [ ] Manual refresh button. `L734`
- [ ] Synchronization status. `L735`
- [ ] Overview section. `L736`
- [ ] Review performance section. `L737`
- [ ] Backlog section. `L738`
- [ ] Historical trends section. `L739`

**Phase 8. Frontend development / Dashboard metrics** (L741)

- [ ] Open pull requests. `L743`
- [ ] Awaiting first review. `L744`
- [ ] Median review latency. `L745`
- [ ] P90 review latency. `L746`
- [ ] Oldest pending PR. `L747`
- [ ] Stale PR count. `L748`
- [ ] Review turnaround within 24 hours. `L749`
- [ ] Review turnaround within 48 hours. `L750`
- [ ] Show the value. `L754`
- [ ] Show the unit. `L755`
- [ ] Show a meaningful label. `L756`
- [ ] Include a tooltip explaining its definition. `L757`
- [ ] Include the date range. `L758`
- [ ] Show the sample size where relevant. `L759`
- [ ] Display unavailable data differently from zero. `L760`
- [ ] Avoid misleading percentage changes when the baseline is zero. `L761`

**Phase 8. Frontend development / Pull request table** (L763)

- [ ] PR number. `L765`
- [ ] PR title. `L766`
- [ ] Author. `L767`
- [ ] Creation date. `L768`
- [ ] Time waiting. `L769`
- [ ] Review status. `L770`
- [ ] Reviewer information when available. `L771`
- [ ] GitHub link. `L772`
- [ ] Sort by waiting time. `L773`
- [ ] Sort by creation date. `L774`
- [ ] Filter by status. `L775`
- [ ] Search by PR title. `L776`
- [ ] Paginate results. `L777`
- [ ] Clearly highlight long-waiting PRs. `L778`
- [ ] Open PR links in a new tab. `L779`
- [ ] Display an empty state when no PRs match. `L780`

**Phase 8. Frontend development / Historical charts** (L782)

- [ ] Review backlog line chart. `L784`
- [ ] Median review latency chart. `L785`
- [ ] P90 review latency chart. `L786`
- [ ] Date-range selector. `L787`
- [ ] Chart tooltips. `L788`
- [ ] Clearly labeled axes. `L789`
- [ ] Consistent time units. `L790`
- [ ] Responsive chart sizing. `L791`
- [ ] Empty historical state. `L792`
- [ ] Missing-data indicators. `L793`
- [ ] Distinguish observed values from estimated values. `L794`

**Phase 8. Frontend development / User interactions** (L796)

- [ ] Add repository modal. `L798`
- [ ] Validate repository format before submission. `L799`
- [ ] Show repository validation errors. `L800`
- [ ] Prevent duplicate tracking. `L801`
- [ ] Show loading state when adding. `L802`
- [ ] Confirm repository removal. `L803`
- [ ] Explain that removal deletes historical data. `L804`
- [ ] Disable buttons while requests are processing. `L805`
- [ ] Prevent accidental duplicate submissions. `L806`
- [ ] Show success notifications. `L807`
- [ ] Show meaningful error notifications. `L808`
- [ ] Handle browser refresh. `L809`
- [ ] Preserve the selected repository in the URL where appropriate. `L810`

**Phase 8. Frontend development / Small frontend details that matter** (L812)

- [ ] No overflowing text. `L814`
- [ ] No inconsistent margins. `L815`
- [ ] No randomly sized cards. `L816`
- [ ] No unnecessary animations. `L817`
- [ ] No excessive gradients. `L818`
- [ ] No generic emoji in place of proper icons. `L819`
- [ ] Consistent icon stroke widths. `L820`
- [ ] Consistent button heights. `L821`
- [ ] Consistent table row heights. `L822`
- [ ] Accessible color contrast. `L823`
- [ ] Keyboard navigation. `L824`
- [ ] Visible focus indicators. `L825`
- [ ] Proper labels for form inputs. `L826`
- [ ] Responsive layout for mobile. `L827`
- [ ] Loading skeletons rather than abrupt blank screens. `L828`
- [ ] Useful empty states rather than empty white space. `L829`

## Milestone 13: Security engineering


**Phase 9. Security engineering** (L831)


**Phase 9. Security engineering / Secret management** (L835)

- [ ] Store GitHub tokens in environment variables. `L837`
- [ ] Never hardcode tokens. `L838`
- [ ] Never commit `.env`. `L839`
- [ ] Provide `.env.example` with placeholder values only. `L840`
- [ ] Avoid logging authentication headers. `L841`
- [ ] Avoid including tokens in exception messages. `L842`
- [ ] Rotate credentials if accidentally exposed. `L843`
- [ ] Use separate credentials for development and deployment. `L844`

**Phase 9. Security engineering / Input security** (L846)

- [ ] Validate repository owner. `L848`
- [ ] Validate repository name. `L849`
- [ ] Validate query parameters. `L850`
- [ ] Validate date ranges. `L851`
- [ ] Validate pagination limits. `L852`
- [ ] Validate sorting fields against an allowlist. `L853`
- [ ] Prevent SQL injection through parameterized queries. `L854`
- [ ] Avoid unsafe HTML rendering. `L855`
- [ ] Avoid exposing internal exceptions. `L856`
- [ ] Configure appropriate CORS rules. `L857`

**Phase 9. Security engineering / Application security** (L859)

- [ ] Understand authentication versus authorization. `L861`
- [ ] Configure secure HTTP communication. `L862`
- [ ] Set sensible request timeouts. `L863`
- [ ] Add rate limiting to expensive application endpoints. `L864`
- [ ] Prevent unrestricted manual synchronization requests. `L865`
- [ ] Configure appropriate security headers. `L866`
- [ ] Avoid exposing Actuator's sensitive endpoints publicly. `L867`
- [ ] Keep dependencies updated. `L868`
- [ ] Scan dependencies for known vulnerabilities. `L869`
- [ ] Define token permissions using least privilege. `L870`

**Phase 9. Security engineering / Important product decision** (L872)

- [ ] Implement user authentication. `L878`
- [ ] Implement authorization. `L879`
- [ ] Securely store credentials. `L880`
- [ ] Isolate each user's repository data. `L881`
- [ ] Prevent users from accessing another user's data. `L882`
- [ ] Define token revocation behavior. `L883`

## Milestone 14: Monitoring, observability and performance


**Phase 12. Monitoring, observability and performance** (L1073)


**Phase 12. Monitoring, observability and performance / Logging** (L1077)

- [ ] Use SLF4J and Logback. `L1079`
- [ ] Use structured logging where practical. `L1080`
- [ ] Add timestamps to log entries. `L1081`
- [ ] Include log severity. `L1082`
- [ ] Include repository identifiers where relevant. `L1083`
- [ ] Include synchronization job identifiers. `L1084`
- [ ] Include request correlation IDs. `L1085`
- [ ] Log synchronization start and completion. `L1086`
- [ ] Log API failures. `L1087`
- [ ] Log retry attempts. `L1088`
- [ ] Log cache failures. `L1089`
- [ ] Avoid logging sensitive information. `L1090`
- [ ] Avoid excessive logging inside loops. `L1091`
- [ ] Use DEBUG, INFO, WARN and ERROR appropriately. `L1092`

**Phase 12. Monitoring, observability and performance / Application monitoring** (L1094)

- [ ] Add Spring Boot Actuator. `L1096`
- [ ] Implement application health checks. `L1097`
- [ ] Monitor database connectivity. `L1098`
- [ ] Monitor GitHub API connectivity. `L1099`
- [ ] Monitor synchronization failures. `L1100`
- [ ] Monitor synchronization duration. `L1101`
- [ ] Monitor cache hit ratio. `L1102`
- [ ] Monitor API response times. `L1103`
- [ ] Monitor HTTP error rates. `L1104`
- [ ] Monitor database connection pool usage. `L1105`
- [ ] Monitor memory usage. `L1106`
- [ ] Monitor CPU usage. `L1107`

**Phase 12. Monitoring, observability and performance / Performance optimization** (L1109)

- [ ] Measure API response times before optimizing. `L1111`
- [ ] Identify slow SQL queries. `L1112`
- [ ] Inspect database execution plans. `L1113`
- [ ] Add indexes based on query patterns. `L1114`
- [ ] Avoid unnecessary database queries. `L1115`
- [ ] Implement pagination. `L1116`
- [ ] Avoid fetching unnecessary GitHub fields. `L1117`
- [ ] Avoid excessive object creation. `L1118`
- [ ] Avoid loading all historical snapshots unnecessarily. `L1119`
- [ ] Optimize chart data retrieval. `L1120`
- [ ] Avoid excessive frontend re-rendering. `L1121`
- [ ] Implement appropriate caching. `L1122`
- [ ] Test with larger repositories. `L1123`
- [ ] Test with thousands of PR records. `L1124`
- [ ] Measure memory consumption during synchronization. `L1125`

**Phase 12. Monitoring, observability and performance / Performance evidence** (L1127)

- [ ] Dashboard API response time. `L1131`
- [ ] Repository validation response time. `L1132`
- [ ] Synchronization duration. `L1133`
- [ ] Database query duration. `L1134`
- [ ] Cache hit rate. `L1135`
- [ ] Number of PRs processed per synchronization. `L1136`
- [ ] Test dataset size. `L1137`
- [ ] Environment used for measurements. `L1138`

## Milestone 15: Product features


**Phase 13. Product features that make DevPulse stand out** (L1142)


**Phase 13. Product features that make DevPulse stand out / Essential features** (L1146)

- [ ] Track multiple repositories. `L1148`
- [ ] Remove tracked repositories. `L1149`
- [ ] Repository search. `L1150`
- [ ] Repository dashboard. `L1151`
- [ ] Pull request table. `L1152`
- [ ] Review latency statistics. `L1153`
- [ ] Backlog statistics. `L1154`
- [ ] Historical charts. `L1155`
- [ ] Manual synchronization. `L1156`
- [ ] Automatic synchronization. `L1157`
- [ ] Last successful sync information. `L1158`
- [ ] Data freshness indicators. `L1159`
- [ ] GitHub links for individual PRs. `L1160`

**Phase 13. Product features that make DevPulse stand out / Advanced features** (L1162)

- [ ] Compare multiple repositories. `L1164`
- [ ] Compare current week against previous week. `L1165`
- [ ] Compare monthly performance. `L1166`
- [ ] Configure review-time targets. `L1167`
- [ ] Identify repositories with increasing backlogs. `L1168`
- [ ] Identify unusually old PRs. `L1169`
- [ ] Export analytics to CSV. `L1170`
- [ ] Filter by date range. `L1171`
- [ ] Filter by PR status. `L1172`
- [ ] Filter by author. `L1173`
- [ ] Display review distribution. `L1174`
- [ ] Show review latency percentiles. `L1175`
- [ ] Show historical backlog growth. `L1176`
- [ ] Display synchronization history. `L1177`
- [ ] Provide deterministic review health insights. `L1178`

**Phase 13. Product features that make DevPulse stand out / Potential future features** (L1180)

- [ ] GitHub OAuth. `L1182`
- [ ] Private repository support. `L1183`
- [ ] Multi-user accounts. `L1184`
- [ ] Team workspaces. `L1185`
- [ ] Configurable notifications. `L1186`
- [ ] Slack integration. `L1187`
- [ ] Repository-level review targets. `L1188`
- [ ] Scheduled analytics reports. `L1189`

## Milestone 16: Deployment


**Phase 11. DevOps and CI/CD / Deployment** (L1052)

- [ ] Deploy the Spring Boot backend. `L1056`
- [ ] Deploy the React frontend. `L1057`
- [ ] Provision PostgreSQL. `L1058`
- [ ] Configure production environment variables. `L1059`
- [ ] Configure HTTPS. `L1060`
- [ ] Configure the production API URL. `L1061`
- [ ] Configure CORS for the deployed frontend. `L1062`
- [ ] Run database migrations. `L1063`
- [ ] Configure persistent storage. `L1064`
- [ ] Configure health checks. `L1065`
- [ ] Test production API connectivity. `L1066`
- [ ] Test a complete user journey on the deployed version. `L1067`
- [ ] Document deployment steps. `L1068`
- [ ] Document rollback procedures. `L1069`

## Milestone 17: Documentation, polish, release and evidence


**Phase 14. Professional documentation** (L1193)


**Phase 14. Professional documentation / README.md** (L1199)

- [ ] Project name and logo. `L1201`
- [ ] One-sentence project description. `L1202`
- [ ] Problem statement. `L1203`
- [ ] Target users. `L1204`
- [ ] Main capabilities. `L1205`
- [ ] Screenshots. `L1206`
- [ ] Live demo link. `L1207`
- [ ] Demo video link. **(you)** `L1208`
- [ ] Technology stack. `L1209`
- [ ] Architecture diagram. `L1210`
- [ ] Database ER diagram. `L1211`
- [ ] Backend setup instructions. `L1212`
- [ ] Frontend setup instructions. `L1213`
- [ ] Docker setup instructions. `L1214`
- [ ] Environment variable documentation. `L1215`
- [ ] API documentation link. `L1216`
- [ ] Testing instructions. `L1217`
- [ ] Deployment instructions. `L1218`
- [ ] Known limitations. `L1219`
- [ ] Future development roadmap. `L1220`
- [ ] License. `L1221`

**Phase 14. Professional documentation / Additional documentation** (L1223)


**Phase 15. Make the development history authentic** (L1274)


**Phase 15. Make the development history authentic / GitHub repository practices** (L1278)

- [ ] Build the application incrementally. `L1280`
- [ ] Maintain meaningful issues. **(you)** `L1281`
- [ ] Use feature branches. **(you)** `L1282`
- [ ] Use descriptive pull request titles. **(you)** `L1283`
- [ ] Explain the purpose of every significant change. **(you)** `L1284`
- [ ] Include testing instructions in pull requests. **(you)** `L1285`
- [ ] Link issues to pull requests. **(you)** `L1286`
- [ ] Review your own changes before merging. **(you)** `L1287`
- [ ] Fix review feedback. **(you)** `L1288`
- [ ] Keep the main branch functional. **(you)** `L1289`
- [ ] Tag actual releases. **(you)** `L1290`
- [ ] Maintain a changelog. `L1291`
- [ ] Document breaking changes. `L1292`
- [ ] Avoid fake commit histories. **(you)** `L1293`
- [ ] Avoid artificially inflating contribution counts. **(you)** `L1294`

**Phase 15. Make the development history authentic / Project management** (L1320)

- [ ] Maintain a roadmap. `L1322`
- [ ] Mark completed milestones. `L1323`
- [ ] Keep known bugs documented. `L1324`
- [ ] Track technical debt. `L1325`
- [ ] Document deferred features. `L1326`
- [ ] Record important implementation challenges. `L1327`
- [ ] Record how you resolved difficult bugs. `L1328`

**Phase 16. Final product polish** (L1334)


**Phase 16. Final product polish / Functional verification** (L1338)

- [ ] Adding a valid repository works. `L1340`
- [ ] Adding an invalid repository produces a useful error. `L1341`
- [ ] Duplicate repositories are rejected. `L1342`
- [ ] Dashboard statistics are accurate. `L1343`
- [ ] Pull request pagination works. `L1344`
- [ ] Review classifications are correct. `L1345`
- [ ] Historical snapshots are accurate. `L1346`
- [ ] Repository renames preserve history. `L1347`
- [ ] GitHub API failures are handled. `L1348`
- [ ] Rate limits are handled. `L1349`
- [ ] Cached data is correctly identified. `L1350`
- [ ] Manual synchronization works. `L1351`
- [ ] Automatic synchronization works. `L1352`
- [ ] Repository deletion requires confirmation. `L1353`
- [ ] Deletion behavior is documented. `L1354`
- [ ] The application recovers after restarting. `L1355`

**Phase 16. Final product polish / Visual verification** (L1357)

- [ ] Desktop layout. `L1359`
- [ ] Laptop layout. `L1360`
- [ ] Tablet layout. `L1361`
- [ ] Mobile layout. `L1362`
- [ ] Light theme. `L1363`
- [ ] Dark theme. `L1364`
- [ ] Consistent typography. `L1365`
- [ ] Consistent spacing. `L1366`
- [ ] Correct chart labels. `L1367`
- [ ] No broken images. `L1368`
- [ ] No console errors. `L1369`
- [ ] No broken navigation. `L1370`
- [ ] No overflowing tables. `L1371`
- [ ] Proper loading states. `L1372`
- [ ] Proper empty states. `L1373`
- [ ] Proper error states. `L1374`

**Phase 16. Final product polish / Final release** (L1376)

- [ ] Run all backend tests. `L1378`
- [ ] Run all frontend tests. `L1379`
- [ ] Run integration tests. `L1380`
- [ ] Run end-to-end tests. `L1381`
- [ ] Run static analysis. `L1382`
- [ ] Run dependency vulnerability checks. `L1383`
- [ ] Verify production environment variables. `L1384`
- [ ] Verify database migrations. `L1385`
- [ ] Verify deployment. `L1386`
- [ ] Verify health checks. `L1387`
- [ ] Test the deployed application. `L1388`
- [ ] Create a GitHub release. `L1389`
- [ ] Update the changelog. `L1390`
- [ ] Update the README. `L1391`
- [ ] Record the final architecture. `L1392`
- [ ] Publish a demonstration video. **(you)** `L1393`

**Phase 17. Evidence that you actually engineered DevPulse** (L1395)

- [ ] Why you chose Java and Spring Boot. **(you)** `L1405`
- [ ] Why you chose PostgreSQL. **(you)** `L1406`
- [ ] Why you chose a modular monolith. **(you)** `L1407`
- [ ] Why the frontend never communicates directly with GitHub. **(you)** `L1408`
- [ ] Why you implemented caching. **(you)** `L1409`
- [ ] How the GitHub rate-limit system works. **(you)** `L1410`
- [ ] Why synchronization bypasses the dashboard cache. **(you)** `L1411`
- [ ] How pagination works. **(you)** `L1412`
- [ ] How you identify bot reviews. **(you)** `L1413`
- [ ] How you calculate median latency. **(you)** `L1414`
- [ ] How you calculate P90. **(you)** `L1415`
- [ ] How you handle PRs that never receive reviews. **(you)** `L1416`
- [ ] How you prevent duplicate PR records. **(you)** `L1417`
- [ ] How you handle repository renames. **(you)** `L1418`
- [ ] How you prevent overlapping synchronization. **(you)** `L1419`
- [ ] How you handle partial failures. **(you)** `L1420`
- [ ] How you prevent stale snapshots from being misleading. **(you)** `L1421`
- [ ] How you optimize database queries. **(you)** `L1422`
- [ ] How you test external API failures. **(you)** `L1423`
- [ ] How you secure GitHub tokens. **(you)** `L1424`
- [ ] How you would scale DevPulse to 10,000 repositories. **(you)** `L1425`
- [ ] What you would change if DevPulse had 100,000 users. **(you)** `L1426`
- [ ] What technical debt remains. **(you)** `L1427`
- [ ] What you would redesign if starting again. **(you)** `L1428`
- [ ] What problem did you encounter? **(you)** `L1432`
- [ ] What was your initial approach? **(you)** `L1433`
- [ ] Why did it fail or become insufficient? **(you)** `L1434`
- [ ] What alternatives did you consider? **(you)** `L1435`
- [ ] What did you implement? **(you)** `L1436`
- [ ] How did you verify the solution? **(you)** `L1437`

**Final master checklist: What should DevPulse contain?** (L1441)


**0%** (L1447)


## The 67 tracker deliverables, mapped

The checklist ends with a 67-item tracker. Each item is a summary of bullets above, so it's done when its milestone's bullets are done.

| Group | Deliverable | Milestone |
|---|---|---|
| Foundation | Project requirements and architecture | 5 |
| Foundation | Java and Spring Boot setup | 1 (done), re-audited in 5 |
| Foundation | Git and GitHub workflow | 5 (you) |
| Foundation | Gradle configuration | 5 |
| Foundation | Development environment | 5 (you) |
| Database and backend | PostgreSQL schema | 7 |
| Database and backend | Flyway migrations | 3 (done), extended in 7 |
| Database and backend | JPA and Hibernate | 7 |
| Database and backend | REST API | 11 |
| Database and backend | DTOs and validation | 7 |
| Database and backend | Global exception handling | 7 |
| Database and backend | Service architecture | 7 |
| GitHub integration | GitHub API client | 8 |
| GitHub integration | Authentication | 8 |
| GitHub integration | Pagination | 8 |
| GitHub integration | Rate-limit handling | 8 |
| GitHub integration | Retry and backoff | 8 |
| GitHub integration | Repository rename handling | 7 (identity by GitHub id) + 8 |
| GitHub integration | API error handling | 8 |
| Analytics engine | Human review classification | 9 |
| Analytics engine | Bot exclusion | 9 |
| Analytics engine | Author exclusion | 9 |
| Analytics engine | Median latency | 9 |
| Analytics engine | P90 latency | 9 |
| Analytics engine | Backlog calculations | 9 |
| Analytics engine | Historical snapshots | 9 |
| Analytics engine | Statistical edge cases | 9 |
| Reliability | Five-minute caching | 10 |
| Reliability | Hourly synchronization | 10 |
| Reliability | Idempotent processing | 10 |
| Reliability | Concurrency protection | 10 |
| Reliability | Transactional updates | 10 |
| Reliability | Sync logs | 10 |
| Reliability | Failure recovery | 10 |
| Reliability | Data freshness | 10 |
| Frontend | React and TypeScript | 12 |
| Frontend | Design system | 12 |
| Frontend | Repository sidebar | 12 |
| Frontend | Dashboard metrics | 12 |
| Frontend | Pull request table | 12 |
| Frontend | Historical charts | 12 |
| Frontend | Loading and error states | 12 |
| Frontend | Responsive layout | 12 |
| Quality and security | JUnit and Mockito | 6 |
| Quality and security | Testcontainers | 6 |
| Quality and security | Frontend tests | 6 |
| Quality and security | End-to-end tests | 6 |
| Quality and security | Input validation | 13 |
| Quality and security | Secret management | 13 |
| Quality and security | Static analysis | 6 |
| Quality and security | Dependency security checks | 6 |
| DevOps | Docker | 6 |
| DevOps | Docker Compose | 6 |
| DevOps | GitHub Actions | 6 |
| DevOps | CI checks | 6 |
| DevOps | Production PostgreSQL | 16 |
| DevOps | Deployment | 16 |
| DevOps | Health monitoring | 14 |
| DevOps | Logging | 14 |
| Professional presentation | Complete README | 17 |
| Professional presentation | Architecture diagrams | 5, refreshed in 17 |
| Professional presentation | Database ER diagram | 5, refreshed in 17 |
| Professional presentation | API documentation | 11 |
| Professional presentation | Architecture Decision Records | 5, then one per decision |
| Professional presentation | Changelog | 5, then every release |
| Professional presentation | Live demo | 16 |
| Professional presentation | Demonstration video | 17 (you) |
