# **DevPulse: Complete engineering checklist from start to finish**

The objective is to make DevPulse look and behave like a professionally engineered software product, with evidence that you personally understand its architecture, implementation, testing, and design decisions.

I would build it as a **production-quality modular monolith**, not as an unnecessarily complicated collection of microservices.

Below is the complete checklist, in implementation order. It includes small details that are often overlooked in student projects.

# **Phase 0. Project planning and engineering discipline**

Before writing code:

- Define DevPulse's primary problem: measuring GitHub pull request review performance.
- Define the target users: engineering teams, maintainers, technical leads.
- Define the main user journeys:
  - Add a public GitHub repository.
  - View repository health.
  - Inspect pending pull requests.
  - Analyze review latency.
  - View historical trends.
  - Remove a tracked repository.
- Write functional requirements.
- Write non-functional requirements:
  - Reliability.
  - Performance.
  - Security.
  - Maintainability.
  - Data accuracy.
  - Availability.
- Define the exact meaning of every metric.
- Define what constitutes a human review.
- Define how bots are identified.
- Define how deleted or renamed repositories are handled.
- Define how stale data is displayed.
- Define what happens when GitHub is unavailable.
- Define what happens when a synchronization job fails.
- Establish an initial system architecture.
- Draw a database ER diagram.
- Draw a request-flow diagram.
- Create a list of API endpoints.
- Create a list of implementation milestones.
- Create GitHub Issues for individual tasks.
- Create a project board with Backlog, Ready, In Progress, Review, and Done.
- Create a `README.md` with the project description and initial architecture.
- Create an `AGENTS.md` or equivalent development guidance file documenting project conventions, build commands, testing rules, and architectural boundaries.
- Create an ADR directory for documenting major engineering decisions.

**Important:** Don't write a 50-page specification before coding. Make decisions progressively and update documentation when the actual implementation changes.

# **Phase 1. Development environment and tooling**

Foundation

### **Programming languages**

- Java 21 or newer LTS version.
- TypeScript.
- SQL.
- HTML5.
- CSS3.
- Basic Bash/Linux commands.
- JSON.
- YAML.

### **Development tools**

- IntelliJ IDEA.
- Visual Studio Code.
- Git.
- GitHub.
- Gradle.
- Docker.
- Docker Compose.
- PostgreSQL.
- Postman or Bruno.
- DBeaver.
- Chrome DevTools.

### **Git configuration**

- Initialize a Git repository.
- Configure `.gitignore`.
- Exclude build directories.
- Exclude IDE-specific files where appropriate.
- Exclude `.env` files.
- Never commit API tokens.
- Create a `main` branch.
- Create feature branches.
- Use descriptive commit messages.
- Keep commits focused on one logical change.
- Avoid committing broken code to `main`.
- Use pull requests even when working independently.
- Review your own pull requests before merging.
- Include test results in pull request descriptions.

Example branch names:

```
feature/github-client
feature/review-analytics
feature/hourly-sync
feature/dashboard
fix/pagination-duplicate-prs
test/review-latency
```

Example commit messages:

```
feat: add GitHub repository validation
feat: implement pull request pagination
fix: exclude pull request authors from review metrics
test: cover bot review exclusion
refactor: separate analytics from GitHub client
docs: document snapshot retention policy
```

Avoid artificial commit splitting. Each commit should represent a real development step.

# **Phase 2. Backend architecture and Java implementation**

### **Java fundamentals to demonstrate**

- Classes and objects.
- Encapsulation.
- Inheritance where appropriate.
- Polymorphism.
- Interfaces.
- Abstract classes.
- Composition.
- Generics.
- Collections.
- Lists, maps, sets, queues.
- HashMap and HashSet.
- Streams.
- Lambda expressions.
- Functional interfaces.
- Optional.
- Records.
- Enums.
- Exception handling.
- Custom exceptions.
- Date and time API.
- BigDecimal where appropriate.
- Immutability.
- Comparable and Comparator.
- Concurrency fundamentals.
- Thread safety.
- Executors.
- Synchronization.

### **Spring Boot**

- Initialize a Spring Boot application.
- Configure Gradle.
- Understand dependency injection.
- Use constructor injection.
- Understand inversion of control.
- Create REST controllers.
- Create service classes.
- Create repository interfaces.
- Create DTOs.
- Create entity classes.
- Configure application properties.
- Use Spring profiles.
- Separate development and production configurations.
- Implement configuration properties.
- Use Jakarta Bean Validation.
- Implement global exception handling.
- Use `@ControllerAdvice`.
- Use `@Transactional` appropriately.
- Understand transaction boundaries.
- Implement scheduled jobs.
- Configure HTTP clients.
- Implement logging.

### **Suggested backend structure**

```
backend/
└── src/
    ├── main/
    │   ├── java/com/devpulse/
    │   │   ├── DevPulseApplication.java
    │   │   │
    │   │   ├── config/
    │   │   ├── controller/
    │   │   ├── service/
    │   │   ├── repository/
    │   │   ├── entity/
    │   │   ├── dto/
    │   │   ├── client/
    │   │   ├── scheduler/
    │   │   ├── analytics/
    │   │   ├── exception/
    │   │   ├── mapper/
    │   │   └── validation/
    │   │
    │   └── resources/
    │       ├── application.yml
    │       ├── application-dev.yml
    │       ├── application-prod.yml
    │       └── db/migration/
    │
    └── test/
        └── java/com/devpulse/
```

Keep packages organized around actual responsibilities. Don't create empty packages merely to make the architecture look bigger.

# **Phase 3. Database engineering**

Critical

Use PostgreSQL as the primary database.

### **Database concepts**

- Relational database design.
- Primary keys.
- Foreign keys.
- Unique constraints.
- Not-null constraints.
- Check constraints.
- One-to-many relationships.
- Many-to-one relationships.
- Database normalization.
- Indexes.
- Composite indexes.
- SQL joins.
- GROUP BY.
- HAVING.
- Aggregate functions.
- Subqueries.
- Common Table Expressions.
- Window functions.
- Transactions.
- Isolation levels.
- Query optimization.
- EXPLAIN ANALYZE.

### **Tables to implement**

**1.&#x20;**`tracked_repositories`

- Repository ID.
- GitHub repository ID.
- Owner.
- Repository name.
- Full repository name.
- Repository URL.
- Default branch.
- Visibility.
- Tracking creation timestamp.
- Last successful synchronization timestamp.
- Last synchronization status.

**2.&#x20;**`pull_requests`

- Internal PR ID.
- GitHub PR ID.
- Repository ID.
- PR number.
- Title.
- Author login.
- Creation timestamp.
- Update timestamp.
- Merge timestamp.
- Closed timestamp.
- Current state.
- PR URL.
- First human review timestamp.
- Last synchronized timestamp.

**3.&#x20;**`reviews`

- Review ID.
- GitHub review ID.
- PR ID.
- Reviewer login.
- Reviewer association.
- Review state.
- Submitted timestamp.
- Whether reviewer is a bot.
- Whether reviewer is the PR author.

**4.&#x20;**`repository_snapshots`

- Snapshot ID.
- Repository ID.
- Snapshot timestamp.
- Total open PRs.
- PRs awaiting first review.
- PRs awaiting additional review.
- Median review latency.
- P90 review latency.
- Oldest pending PR age.
- Stale PR count.
- Synchronization success indicator.

**5.&#x20;**`sync_logs`

- Sync ID.
- Repository ID.
- Start timestamp.
- Completion timestamp.
- Duration.
- Sync status.
- Number of PRs processed.
- Number of reviews processed.
- Error category.
- Retry count.

### **Database quality**

- Use Flyway for version-controlled migrations.
- Never rely on Hibernate automatically creating production tables.
- Add foreign keys.
- Add unique constraints on GitHub IDs.
- Prevent duplicate snapshots for the same repository and snapshot interval.
- Add indexes for frequently queried columns.
- Index repository IDs and timestamps.
- Use appropriate timestamp types.
- Store timestamps in UTC.
- Use database transactions for related updates.
- Avoid storing redundant information without justification.
- Avoid N+1 queries.
- Implement database pagination.
- Define a data-retention policy.
- Document how deleting a repository affects associated records.
- Test migrations against a clean database.
- Test migrations against an existing database.

### **Additional engineering detail**

- Use database-generated IDs for internal entities.
- Preserve GitHub's original IDs separately.
- Handle repository renames without changing the internal repository identity.
- Use optimistic locking where concurrent updates could conflict.
- Define unique indexes that prevent duplicate PR records.
- Avoid deleting records accidentally when a sync returns incomplete data.
- Ensure a failed sync cannot leave partially updated analytics.

# **Phase 4. GitHub API integration**

This is one of the most important parts of DevPulse.

### **GitHub API fundamentals**

- Understand REST API principles.
- Understand HTTP methods.
- Understand HTTP status codes.
- Understand request headers.
- Understand response headers.
- Understand JSON serialization.
- Understand pagination.
- Understand authentication.
- Understand rate limits.
- Understand API versioning.
- Understand timeouts.
- Understand retries.
- Understand idempotency.

### **GitHub integration**

- Create a GitHub API client.
- Configure authentication through environment variables.
- Validate repository existence.
- Retrieve repository metadata.
- Retrieve open pull requests.
- Retrieve closed pull requests when needed.
- Retrieve pull request reviews.
- Retrieve individual pull request details.
- Retrieve review submission timestamps.
- Retrieve author information.
- Retrieve bot-account information.
- Retrieve repository rename information.
- Handle repository redirects.
- Handle deleted repositories.
- Handle private repository responses.
- Handle inaccessible repositories.
- Handle malformed responses.
- Handle missing optional fields.

### **Pagination**

- Implement pagination for pull requests.
- Implement pagination for reviews.
- Follow GitHub's pagination links or equivalent documented pagination metadata.
- Process every page.
- Handle empty pages.
- Prevent duplicate records.
- Handle interruptions during pagination.
- Avoid loading unnecessarily large datasets into memory.

### **Rate-limit management**

- Read rate-limit response headers.
- Track remaining requests.
- Track reset timestamps.
- Handle HTTP 403 rate-limit responses.
- Handle secondary rate limits.
- Handle HTTP 429 responses where returned.
- Implement exponential backoff.
- Add bounded retry attempts.
- Add jitter to retries.
- Avoid retrying permanent errors.
- Avoid simultaneous unnecessary requests.
- Log rate-limit events without exposing tokens.

### **Error handling**

Create meaningful internal exception categories:

- `RepositoryNotFoundException`
- `GitHubRateLimitException`
- `GitHubAuthenticationException`
- `GitHubUnavailableException`
- `GitHubApiException`
- `InvalidRepositoryException`

Make sure internal stack traces never appear in public API responses.

# **Phase 5. Review analytics engine**

The intellectual core of DevPulse

This phase deserves particular attention because it is what makes the product more than a CRUD application.

### **Review classification**

- Identify the PR author.
- Identify the reviewer.
- Detect bot accounts.
- Exclude author self-reviews.
- Distinguish submitted reviews from ordinary comments.
- Distinguish approved reviews.
- Distinguish change-request reviews.
- Distinguish commented reviews.
- Handle dismissed reviews consistently.
- Handle multiple reviews from one reviewer.
- Handle multiple reviewers.
- Handle reviews submitted at identical timestamps.
- Handle reviews submitted before the PR's recorded creation time caused by inconsistent or imported data.

### **Review latency calculations**

- Calculate first human review latency.
- Calculate median latency.
- Calculate P90 latency.
- Calculate average latency.
- Calculate minimum latency.
- Calculate maximum latency.
- Calculate percentage reviewed within 24 hours.
- Calculate percentage reviewed within 48 hours.
- Calculate percentage reviewed within a configurable target.
- Handle PRs with no reviews.
- Handle negative or invalid durations.
- Handle empty datasets.
- Handle large datasets.
- Use consistent percentile methodology.
- Document whether percentiles use nearest-rank or interpolation.

### **Backlog analytics**

- Calculate total open PRs.
- Calculate PRs awaiting first review.
- Calculate PRs awaiting additional review.
- Calculate PRs older than 24 hours.
- Calculate PRs older than 48 hours.
- Calculate PRs older than seven days.
- Calculate oldest pending PR.
- Calculate median age of pending PRs.
- Calculate backlog growth.
- Calculate backlog reduction.
- Compare current and previous periods.

### **Important statistical decisions**

- Separate completed-review latency from pending-review age.
- Do not treat unreviewed PRs as if they had zero review latency.
- Avoid survivorship bias when presenting review statistics.
- Clearly identify the population used in each calculation.
- Define what happens when a PR is closed without review.
- Define what happens when a PR is reopened.
- Define what happens when review history changes.
- Avoid comparing periods with insufficient data without warning.
- Clearly distinguish missing data from zero.
- Show sample sizes alongside statistical metrics.

### **Historical trend analysis**

- Generate hourly snapshots.
- Preserve historical snapshots.
- Avoid duplicate snapshots.
- Calculate changes over time.
- Support 7-day views.
- Support 30-day views.
- Support 90-day views.
- Support custom date ranges.
- Display missing-data periods.
- Distinguish actual historical observations from reconstructed data.
- Document the date on which tracking began.

### **Independent analytics tests**

Create test datasets specifically for:

- No PRs.
- One PR.
- Multiple PRs.
- All PRs reviewed.
- No PRs reviewed.
- Only bot reviews.
- Author-only reviews.
- Multiple reviews on one PR.
- Very old PRs.
- PRs closed without review.
- Reopened PRs.
- Missing review timestamps.
- Duplicate review events.
- Out-of-order events.

**Do not place all these calculations inside your controller or entity classes.** Build a dedicated analytics service with clearly defined inputs and outputs.

# **Phase 6. Caching and synchronization**

### **Caching**

- Understand cache-aside architecture.
- Implement a five-minute cache.
- Define cache keys.
- Separate repository metadata caching from PR caching.
- Define expiration behavior.
- Implement cache invalidation.
- Prevent duplicate concurrent cache misses where appropriate.
- Handle stale cached responses.
- Track cache hits.
- Track cache misses.
- Track cache expiration.
- Display data freshness to the frontend.
- Never store sensitive tokens in cached responses.

You can begin with Spring's caching abstractions and an in-memory cache. Redis is optional, not mandatory.

### **Hourly synchronization**

- Implement a scheduled synchronization job.
- Retrieve all tracked repositories.
- Process repositories independently.
- Retrieve fresh GitHub data, bypassing the normal dashboard cache.
- Retrieve all relevant PR pages.
- Retrieve necessary review information.
- Update existing PR records.
- Insert new PR records.
- Detect changed PR states.
- Detect repository renames.
- Preserve historical repository identity.
- Update first-review timestamps.
- Generate repository snapshots.
- Write synchronization logs.
- Record job duration.
- Record failed repositories.
- Retry transient failures.
- Avoid overlapping jobs.
- Handle application restarts.
- Handle partial failures.
- Avoid saving misleading snapshots after incomplete synchronization.
- Implement a manual synchronization endpoint with appropriate rate limiting.
- Provide a last-successful-sync timestamp.

### **Concurrency and reliability**

- Understand Java concurrency.
- Understand thread pools.
- Understand scheduled executors.
- Protect against duplicate processing.
- Use appropriate transaction boundaries.
- Consider optimistic locking.
- Ensure synchronization is idempotent.
- Consider database-backed locking if multiple application instances are deployed.
- Implement graceful shutdown.
- Ensure an interrupted job can safely run again.

# **Phase 7. REST API development**

Design the API before connecting it to React.

### **Suggested endpoints**

| Method | Endpoint                               | Purpose                   |
| ------ | -------------------------------------- | ------------------------- |
| POST   | `/api/repositories`                    | Track repository          |
| GET    | `/api/repositories`                    | List tracked repositories |
| GET    | `/api/repositories/{id}`               | Repository details        |
| DELETE | `/api/repositories/{id}`               | Remove repository         |
| GET    | `/api/repositories/{id}/dashboard`     | Dashboard statistics      |
| GET    | `/api/repositories/{id}/pull-requests` | PR listing                |
| GET    | `/api/repositories/{id}/snapshots`     | Historical snapshots      |
| GET    | `/api/repositories/{id}/analytics`     | Review analytics          |
| POST   | `/api/repositories/{id}/sync`          | Request manual sync       |
| GET    | `/api/repositories/{id}/sync-status`   | Synchronization status    |
| GET    | `/api/health`                          | Application health        |

### **API engineering details**

- Use correct HTTP methods.
- Use appropriate status codes.
- Validate all incoming requests.
- Validate repository owner and name.
- Define consistent response DTOs.
- Define consistent error DTOs.
- Implement pagination.
- Implement sorting.
- Implement filtering.
- Handle missing resources with 404.
- Handle invalid inputs with 400.
- Handle rate limits with appropriate 429 responses.
- Handle unexpected errors with 500.
- Use consistent timestamp formats.
- Avoid exposing database entities directly.
- Avoid returning unnecessary GitHub response fields.
- Document every endpoint.
- Implement OpenAPI documentation.
- Test endpoints independently.
- Avoid returning stack traces.
- Avoid ambiguous endpoint naming.

### **API quality**

- Use request DTOs.
- Use response DTOs.
- Separate internal models from public contracts.
- Handle null values intentionally.
- Ensure errors are actionable but don't reveal internals.
- Keep response structures consistent.
- Add request correlation IDs for debugging.

# **Phase 8. Frontend development**

User-facing product

### **Frontend foundations**

- React.
- TypeScript.
- JavaScript ES6+.
- HTML5.
- CSS3.
- React components.
- Props.
- State.
- Hooks.
- `useState`.
- `useEffect`.
- `useMemo`.
- `useCallback`.
- React Context where appropriate.
- Component composition.
- Conditional rendering.
- Event handling.
- Form validation.
- Asynchronous JavaScript.
- Promises.
- `async/await`.
- Fetch API.
- HTTP error handling.
- TypeScript interfaces and types.
- Type-safe API responses.

### **Frontend architecture**

Use a structure similar to:

```
frontend/
└── src/
    ├── components/
    │   ├── layout/
    │   ├── dashboard/
    │   ├── charts/
    │   ├── repository/
    │   ├── pull-requests/
    │   └── common/
    │
    ├── pages/
    ├── hooks/
    ├── services/
    ├── types/
    ├── utils/
    ├── context/
    ├── styles/
    └── assets/
```

### **Design system**

- Define a product logo.
- Define a consistent color palette.
- Define typography.
- Define font sizes.
- Define spacing scale.
- Define border radius.
- Define shadows.
- Define button styles.
- Define input styles.
- Define card styles.
- Define table styles.
- Define modal styles.
- Define tooltips.
- Define icon conventions.
- Create reusable design tokens.
- Establish consistent component naming.
- Avoid arbitrary CSS values everywhere.

### **Dashboard layout**

[Pulsar: GitHub PR Dashboard](https://images.openai.com/static-rsc-4/FJXrTZHZNoX9Ll0wuTFi7mPChui939L0Kk1pibD8Yu4t3dTpO7zVUvTx80r0coCZEAu8KM7lSpNvhReME3Ba-ipS6T6BUvTPvNkWVoup_sQeMwlvVRlXnBK7KJNS6lzqWTLC3WZsGFU4xTj4guBi6zYdsiFGrWtNub7z31wHVWo?purpose=inline)

[pulsar.arkham-advisory.com](https://pulsar.arkham-advisory.com/?utm_source=chatgpt.com)

- Left sidebar.
- DevPulse logo.
- Tracked repository list.
- Add repository button.
- Repository search.
- Selected repository indicator.
- Repository settings.
- Main dashboard.
- Dashboard header.
- Repository name.
- GitHub repository link.
- Last synchronized timestamp.
- Manual refresh button.
- Synchronization status.
- Overview section.
- Review performance section.
- Backlog section.
- Historical trends section.

### **Dashboard metrics**

- Open pull requests.
- Awaiting first review.
- Median review latency.
- P90 review latency.
- Oldest pending PR.
- Stale PR count.
- Review turnaround within 24 hours.
- Review turnaround within 48 hours.

For every metric:

- Show the value.
- Show the unit.
- Show a meaningful label.
- Include a tooltip explaining its definition.
- Include the date range.
- Show the sample size where relevant.
- Display unavailable data differently from zero.
- Avoid misleading percentage changes when the baseline is zero.

### **Pull request table**

- PR number.
- PR title.
- Author.
- Creation date.
- Time waiting.
- Review status.
- Reviewer information when available.
- GitHub link.
- Sort by waiting time.
- Sort by creation date.
- Filter by status.
- Search by PR title.
- Paginate results.
- Clearly highlight long-waiting PRs.
- Open PR links in a new tab.
- Display an empty state when no PRs match.

### **Historical charts**

- Review backlog line chart.
- Median review latency chart.
- P90 review latency chart.
- Date-range selector.
- Chart tooltips.
- Clearly labeled axes.
- Consistent time units.
- Responsive chart sizing.
- Empty historical state.
- Missing-data indicators.
- Distinguish observed values from estimated values.

### **User interactions**

- Add repository modal.
- Validate repository format before submission.
- Show repository validation errors.
- Prevent duplicate tracking.
- Show loading state when adding.
- Confirm repository removal.
- Explain that removal deletes historical data.
- Disable buttons while requests are processing.
- Prevent accidental duplicate submissions.
- Show success notifications.
- Show meaningful error notifications.
- Handle browser refresh.
- Preserve the selected repository in the URL where appropriate.

### **Small frontend details that matter**

- No overflowing text.
- No inconsistent margins.
- No randomly sized cards.
- No unnecessary animations.
- No excessive gradients.
- No generic emoji in place of proper icons.
- Consistent icon stroke widths.
- Consistent button heights.
- Consistent table row heights.
- Accessible color contrast.
- Keyboard navigation.
- Visible focus indicators.
- Proper labels for form inputs.
- Responsive layout for mobile.
- Loading skeletons rather than abrupt blank screens.
- Useful empty states rather than empty white space.

# **Phase 9. Security engineering**

A project involving external API tokens and repository information should demonstrate security awareness.

### **Secret management**

- Store GitHub tokens in environment variables.
- Never hardcode tokens.
- Never commit `.env`.
- Provide `.env.example` with placeholder values only.
- Avoid logging authentication headers.
- Avoid including tokens in exception messages.
- Rotate credentials if accidentally exposed.
- Use separate credentials for development and deployment.

### **Input security**

- Validate repository owner.
- Validate repository name.
- Validate query parameters.
- Validate date ranges.
- Validate pagination limits.
- Validate sorting fields against an allowlist.
- Prevent SQL injection through parameterized queries.
- Avoid unsafe HTML rendering.
- Avoid exposing internal exceptions.
- Configure appropriate CORS rules.

### **Application security**

- Understand authentication versus authorization.
- Configure secure HTTP communication.
- Set sensible request timeouts.
- Add rate limiting to expensive application endpoints.
- Prevent unrestricted manual synchronization requests.
- Configure appropriate security headers.
- Avoid exposing Actuator's sensitive endpoints publicly.
- Keep dependencies updated.
- Scan dependencies for known vulnerabilities.
- Define token permissions using least privilege.

### **Important product decision**

If DevPulse initially supports public repositories only, explicitly document that.

If you later introduce private repository support:

- Implement user authentication.
- Implement authorization.
- Securely store credentials.
- Isolate each user's repository data.
- Prevent users from accessing another user's data.
- Define token revocation behavior.

Don't claim multi-user security without actually implementing it.

# **Phase 10. Testing and quality assurance**

Non-negotiable

### **Unit testing**

Use JUnit 5 and Mockito.

- Test every major analytics calculation.
- Test repository validation.
- Test PR classification.
- Test bot exclusion.
- Test author exclusion.
- Test median calculations.
- Test P90 calculations.
- Test date calculations.
- Test empty collections.
- Test null values.
- Test boundary conditions.
- Test exception handling.
- Test cache expiration logic.
- Test retry policies.

### **Integration testing**

- Test Spring controllers.
- Test service-to-repository interaction.
- Test database persistence.
- Test entity relationships.
- Test transactions.
- Test migrations.
- Test repository deletion.
- Test duplicate prevention.
- Test snapshot persistence.
- Test concurrent updates.

### **Testcontainers**

- Start PostgreSQL using Testcontainers.
- Run integration tests against actual PostgreSQL.
- Test Flyway migrations.
- Test SQL queries.
- Test constraints and indexes.
- Ensure test data is isolated.
- Clean up test resources.

### **GitHub API testing**

Mock external API responses rather than relying on the live internet.

- Successful API response.
- Empty response.
- Invalid JSON.
- 401 unauthorized.
- 403 forbidden.
- 404 not found.
- 429 too many requests.
- 500 server error.
- Request timeout.
- Multiple pagination pages.
- Repository rename.
- Deleted repository.
- Rate-limit exhaustion.
- Retry exhaustion.

### **Frontend testing**

- Component rendering tests.
- Button interaction tests.
- Form validation tests.
- Loading-state tests.
- Error-state tests.
- Dashboard rendering tests.
- Chart rendering tests.
- Table sorting tests.
- Repository addition tests.
- Repository removal confirmation tests.

Use React Testing Library and Vitest. Playwright is a good option for browser-level testing.

### **End-to-end testing**

Test complete user journeys:

- Open DevPulse.
- Add `react/react`.
- Verify repository validation.
- Load dashboard.
- Inspect review statistics.
- Open a pending PR.
- View historical trends.
- Trigger synchronization.
- Confirm data freshness updates.
- Remove repository.
- Verify deletion behavior.

### **Code quality**

- Configure Checkstyle or another Java style checker.
- Configure ESLint.
- Configure Prettier.
- Run formatting checks.
- Run static analysis.
- Use SonarQube or SonarCloud if useful.
- Check for unused dependencies.
- Remove unused imports.
- Remove dead code.
- Avoid unnecessarily long methods.
- Avoid massive classes.
- Avoid duplicated logic.
- Avoid unnecessary abstractions.
- Review naming conventions.
- Document complex business logic.
- Fix warnings rather than suppressing them indiscriminately.

**Do not chase a particular test count or 100% coverage.** Focus on critical business logic, meaningful edge cases, and the quality of assertions.

# **Phase 11. DevOps and CI/CD**

### **Docker**

- Write a backend Dockerfile.
- Write a frontend Dockerfile if deploying the frontend separately.
- Use multi-stage builds.
- Use appropriate production base images.
- Avoid running containers as root.
- Configure container environment variables.
- Add health checks.
- Configure persistent database storage.
- Configure container networking.
- Add Docker Compose.
- Verify a clean startup.
- Verify application recovery after restart.
- Verify database persistence after restart.

### **GitHub Actions**

[GitHub Actions Tutorial - DEV Community](https://images.openai.com/static-rsc-4/ATtPRc3yIrJ8Tp-PN-7DGnX_4MueKnjJvnz0h__y50-seOw21A-CyfvONLV8cUY82AnQYO5EjsqQU83e2S9N2lIISZBFjykYf8xAI3Ya2YuorQi3GVDOw2RD-LDLtX8bAiuo3R4i_gMRcymEjrMfpCi1AALHx2uPFhiz3NoZgLY?purpose=inline)

[dev.to](https://dev.to/husamahmud/github-actions-tutorial-13ad?utm_source=chatgpt.com)

Create automated workflows for:

- Backend compilation.
- Backend unit tests.
- Backend integration tests.
- Frontend build.
- Frontend tests.
- Linting.
- Formatting verification.
- Dependency checks.
- Docker image build.
- Pull request validation.

### **CI rules**

- Run workflows on pull requests.
- Run workflows on pushes to `main`.
- Require successful checks before merging.
- Protect the main branch.
- Avoid exposing secrets to untrusted pull request code.
- Cache dependencies appropriately.
- Fail builds when tests fail.
- Keep build logs understandable.

### **Deployment**

Choose a straightforward deployment setup.

- Deploy the Spring Boot backend.
- Deploy the React frontend.
- Provision PostgreSQL.
- Configure production environment variables.
- Configure HTTPS.
- Configure the production API URL.
- Configure CORS for the deployed frontend.
- Run database migrations.
- Configure persistent storage.
- Configure health checks.
- Test production API connectivity.
- Test a complete user journey on the deployed version.
- Document deployment steps.
- Document rollback procedures.

You don't need Kubernetes for this project.

# **Phase 12. Monitoring, observability and performance**

This phase makes DevPulse resemble a real operational application rather than a website that merely works on your laptop.

### **Logging**

- Use SLF4J and Logback.
- Use structured logging where practical.
- Add timestamps to log entries.
- Include log severity.
- Include repository identifiers where relevant.
- Include synchronization job identifiers.
- Include request correlation IDs.
- Log synchronization start and completion.
- Log API failures.
- Log retry attempts.
- Log cache failures.
- Avoid logging sensitive information.
- Avoid excessive logging inside loops.
- Use DEBUG, INFO, WARN and ERROR appropriately.

### **Application monitoring**

- Add Spring Boot Actuator.
- Implement application health checks.
- Monitor database connectivity.
- Monitor GitHub API connectivity.
- Monitor synchronization failures.
- Monitor synchronization duration.
- Monitor cache hit ratio.
- Monitor API response times.
- Monitor HTTP error rates.
- Monitor database connection pool usage.
- Monitor memory usage.
- Monitor CPU usage.

### **Performance optimization**

- Measure API response times before optimizing.
- Identify slow SQL queries.
- Inspect database execution plans.
- Add indexes based on query patterns.
- Avoid unnecessary database queries.
- Implement pagination.
- Avoid fetching unnecessary GitHub fields.
- Avoid excessive object creation.
- Avoid loading all historical snapshots unnecessarily.
- Optimize chart data retrieval.
- Avoid excessive frontend re-rendering.
- Implement appropriate caching.
- Test with larger repositories.
- Test with thousands of PR records.
- Measure memory consumption during synchronization.

### **Performance evidence**

Document actual measurements:

- Dashboard API response time.
- Repository validation response time.
- Synchronization duration.
- Database query duration.
- Cache hit rate.
- Number of PRs processed per synchronization.
- Test dataset size.
- Environment used for measurements.

Never invent benchmarks. Record the hardware, deployment environment, dataset size and methodology so someone can reproduce your results.

# **Phase 13. Product features that make DevPulse stand out**

After the core product is reliable, add features that provide genuine analytical value.

### **Essential features**

- Track multiple repositories.
- Remove tracked repositories.
- Repository search.
- Repository dashboard.
- Pull request table.
- Review latency statistics.
- Backlog statistics.
- Historical charts.
- Manual synchronization.
- Automatic synchronization.
- Last successful sync information.
- Data freshness indicators.
- GitHub links for individual PRs.

### **Advanced features**

- Compare multiple repositories.
- Compare current week against previous week.
- Compare monthly performance.
- Configure review-time targets.
- Identify repositories with increasing backlogs.
- Identify unusually old PRs.
- Export analytics to CSV.
- Filter by date range.
- Filter by PR status.
- Filter by author.
- Display review distribution.
- Show review latency percentiles.
- Show historical backlog growth.
- Display synchronization history.
- Provide deterministic review health insights.

### **Potential future features**

- GitHub OAuth.
- Private repository support.
- Multi-user accounts.
- Team workspaces.
- Configurable notifications.
- Slack integration.
- Repository-level review targets.
- Scheduled analytics reports.

Don't implement every advanced feature before the initial release. A complete, reliable core application is the priority.

# **Phase 14. Professional documentation**

Essential for recruiters

Your GitHub repository should be understandable without you having to explain it personally.

### **README.md**

- Project name and logo.
- One-sentence project description.
- Problem statement.
- Target users.
- Main capabilities.
- Screenshots.
- Live demo link.
- Demo video link.
- Technology stack.
- Architecture diagram.
- Database ER diagram.
- Backend setup instructions.
- Frontend setup instructions.
- Docker setup instructions.
- Environment variable documentation.
- API documentation link.
- Testing instructions.
- Deployment instructions.
- Known limitations.
- Future development roadmap.
- License.

### **Additional documentation**

Create:

```
docs/
├── architecture/
│   ├── system-design.md
│   ├── database-design.md
│   ├── api-design.md
│   └── synchronization-flow.md
│
├── decisions/
│   ├── 001-modular-monolith.md
│   ├── 002-postgresql.md
│   ├── 003-hourly-snapshots.md
│   ├── 004-cache-strategy.md
│   └── 005-review-latency-calculation.md
│
├── testing/
│   ├── testing-strategy.md
│   └── test-cases.md
│
├── deployment/
│   └── deployment-guide.md
│
└── operations/
    ├── troubleshooting.md
    └── failure-recovery.md
```

### **Architecture Decision Records**

For each important decision, document:

- The problem.
- The decision.
- Alternatives considered.
- Why the chosen approach was appropriate.
- Disadvantages.
- Consequences.
- Circumstances under which you might reconsider it.

For example:

**Why PostgreSQL instead of MongoDB?**

Discuss relational entities, foreign keys, consistency, aggregation queries, historical snapshots and the trade-offs of a relational model.

Do not write generic explanations copied from documentation. Explain why the decision makes sense for DevPulse.

# **Phase 15. Make the development history authentic**

This phase is particularly important for avoiding the appearance of a one-shot AI-generated project.

### **GitHub repository practices**

- Build the application incrementally.
- Maintain meaningful issues.
- Use feature branches.
- Use descriptive pull request titles.
- Explain the purpose of every significant change.
- Include testing instructions in pull requests.
- Link issues to pull requests.
- Review your own changes before merging.
- Fix review feedback.
- Keep the main branch functional.
- Tag actual releases.
- Maintain a changelog.
- Document breaking changes.
- Avoid fake commit histories.
- Avoid artificially inflating contribution counts.

### **Your pull request template**

Create `.github/PULL_REQUEST_TEMPLATE.md`.

Include:

- What changed?
- Why was the change necessary?
- How was it implemented?
- What alternatives were considered?
- How was it tested?
- Are there database migration changes?
- Are there API changes?
- Are there security implications?
- Are there screenshots if the UI changed?

### **Issue templates**

Create templates for:

- Bug reports.
- Feature requests.
- Engineering improvements.

### **Project management**

- Maintain a roadmap.
- Mark completed milestones.
- Keep known bugs documented.
- Track technical debt.
- Document deferred features.
- Record important implementation challenges.
- Record how you resolved difficult bugs.

**A genuine debugging story is more convincing than a polished but unexplained codebase.**

For example, document how you discovered that GitHub repository renames caused historical records to become disconnected, what your initial implementation did incorrectly, and how you corrected the identity model.

# **Phase 16. Final product polish**

Before releasing DevPulse:

### **Functional verification**

- Adding a valid repository works.
- Adding an invalid repository produces a useful error.
- Duplicate repositories are rejected.
- Dashboard statistics are accurate.
- Pull request pagination works.
- Review classifications are correct.
- Historical snapshots are accurate.
- Repository renames preserve history.
- GitHub API failures are handled.
- Rate limits are handled.
- Cached data is correctly identified.
- Manual synchronization works.
- Automatic synchronization works.
- Repository deletion requires confirmation.
- Deletion behavior is documented.
- The application recovers after restarting.

### **Visual verification**

- Desktop layout.
- Laptop layout.
- Tablet layout.
- Mobile layout.
- Light theme.
- Dark theme.
- Consistent typography.
- Consistent spacing.
- Correct chart labels.
- No broken images.
- No console errors.
- No broken navigation.
- No overflowing tables.
- Proper loading states.
- Proper empty states.
- Proper error states.

### **Final release**

- Run all backend tests.
- Run all frontend tests.
- Run integration tests.
- Run end-to-end tests.
- Run static analysis.
- Run dependency vulnerability checks.
- Verify production environment variables.
- Verify database migrations.
- Verify deployment.
- Verify health checks.
- Test the deployed application.
- Create a GitHub release.
- Update the changelog.
- Update the README.
- Record the final architecture.
- Publish a demonstration video.

# **Phase 17. Evidence that you actually engineered DevPulse**

This is the part I would take especially seriously.

You should be able to demonstrate your understanding, not just show a website.

Create a folder called `engineering-notes/` containing your own notes.

Document the following:

- Why you chose Java and Spring Boot.
- Why you chose PostgreSQL.
- Why you chose a modular monolith.
- Why the frontend never communicates directly with GitHub.
- Why you implemented caching.
- How the GitHub rate-limit system works.
- Why synchronization bypasses the dashboard cache.
- How pagination works.
- How you identify bot reviews.
- How you calculate median latency.
- How you calculate P90.
- How you handle PRs that never receive reviews.
- How you prevent duplicate PR records.
- How you handle repository renames.
- How you prevent overlapping synchronization.
- How you handle partial failures.
- How you prevent stale snapshots from being misleading.
- How you optimize database queries.
- How you test external API failures.
- How you secure GitHub tokens.
- How you would scale DevPulse to 10,000 repositories.
- What you would change if DevPulse had 100,000 users.
- What technical debt remains.
- What you would redesign if starting again.

For each difficult feature, try to explain:

1. What problem did you encounter?
2. What was your initial approach?
3. Why did it fail or become insufficient?
4. What alternatives did you consider?
5. What did you implement?
6. How did you verify the solution?

You don't need to manufacture problems to fill these notes. Record real engineering decisions as they happen.

# **Final master checklist: What should DevPulse contain?**

Here is the consolidated priority list. Use it to track your actual completion.

**DevPulse development tracker**

# **0%**

0 of 67 engineering deliverables completed

**1. Foundation**

0/5

Project requirements and architecture

Java and Spring Boot setup

Git and GitHub workflow

Gradle configuration

Development environment

**2. Database and backend**

0/7

PostgreSQL schema

Flyway migrations

JPA and Hibernate

REST API

DTOs and validation

Global exception handling

Service architecture

**3. GitHub integration**

0/7

GitHub API client

Authentication

Pagination

Rate-limit handling

Retry and backoff

Repository rename handling

API error handling

**4. Analytics engine**

0/8

Human review classification

Bot exclusion

Author exclusion

Median latency

P90 latency

Backlog calculations

Historical snapshots

Statistical edge cases

**5. Reliability**

0/8

Five-minute caching

Hourly synchronization

Idempotent processing

Concurrency protection

Transactional updates

Sync logs

Failure recovery

Data freshness

**6. Frontend**

0/8

React and TypeScript

Design system

Repository sidebar

Dashboard metrics

Pull request table

Historical charts

Loading and error states

Responsive layout

**7. Quality and security**

0/8

JUnit and Mockito

Testcontainers

Frontend tests

End-to-end tests

Input validation

Secret management

Static analysis

Dependency security checks

**8. DevOps**

0/8

Docker

Docker Compose

GitHub Actions

CI checks

Production PostgreSQL

Deployment

Health monitoring

Logging

**9. Professional presentation**

0/8

Complete README

Architecture diagrams

Database ER diagram

API documentation

Architecture Decision Records

Changelog

Live demo

Demonstration video

Reset checklist

# **My recommended final technology stack**

I would keep this stack relatively fixed rather than continually adding technologies.

| Layer             | Technology                         |
| ----------------- | ---------------------------------- |
| Language          | Java 21+                           |
| Backend           | Spring Boot                        |
| Build             | Gradle                             |
| API               | REST, JSON                         |
| Database          | PostgreSQL                         |
| ORM               | Spring Data JPA / Hibernate        |
| Migrations        | Flyway                             |
| External API      | GitHub REST API                    |
| Cache             | Spring Cache / Caffeine            |
| Frontend          | React + TypeScript                 |
| Styling           | CSS / Tailwind CSS                 |
| Charts            | Recharts                           |
| Backend tests     | JUnit 5 + Mockito                  |
| Integration tests | Testcontainers                     |
| Frontend tests    | Vitest + React Testing Library     |
| E2E tests         | Playwright                         |
| Containers        | Docker + Docker Compose            |
| CI/CD             | GitHub Actions                     |
| Documentation     | OpenAPI / Swagger                  |
| Monitoring        | Spring Boot Actuator               |
| Logging           | SLF4J / Logback                    |
| Deployment        | Cloud hosting + managed PostgreSQL |

## **The five rules I would never compromise on**

1. **Understand every important line of code.** Don't include a sophisticated implementation that you cannot explain.
2. **Test actual edge cases.** Especially GitHub API failures, statistical calculations, pagination, and concurrent synchronization.
3. **Make every architectural decision defensible.** Explain why you chose a technology or design instead of blindly following a tutorial.
4. **Maintain a genuine development history.** Real issues, real commits, real pull requests, and real debugging.
5. **Never exaggerate.** Don't claim scalability, test coverage, performance, or production readiness that you haven't demonstrated.

The ultimate objective is that an experienced software engineer can clone DevPulse, run it, inspect its code, challenge your architectural decisions, and find a coherent, tested implementation behind the interface.

**That is what will make DevPulse look like an engineer built it rather than someone prompted an AI to build an application.**