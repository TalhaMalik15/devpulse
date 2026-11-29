# 008. Use React, TypeScript and Vite, with plain CSS and Recharts

- **Status:** Accepted
- **Date:** 2026-11-28 (recording the Milestone 4 choices and the Milestone 12 chart decision)

## Problem

DevPulse needs a dashboard: a repository list, metric cards, a PR table and several time-series
charts, served under a strict Content-Security-Policy.

## Decision

React 19 with TypeScript, built by Vite; styling with plain CSS and design tokens (CSS custom
properties); charts with Recharts from Milestone 12, replacing the hand-drawn SVG history chart.

## Alternatives considered

- **Server-rendered pages (Thymeleaf).** Fewer moving parts, but interactive filters, hover tooltips
  and client-side state would turn into scattered JavaScript.
- **Angular or Vue.** Both capable; React was chosen for its ecosystem and because it's the most
  widely used in industry, which matters for a portfolio project.
- **Tailwind CSS.** Fast to write, but it adds a build step and long class lists. The checklist
  allows either; DevPulse's design system is small enough that design tokens in plain CSS express it
  directly, and the CSS stays readable to anyone who knows CSS.
- **Keep hand-drawn SVG charts.** The current chart is small and fully understood, but Milestone 12
  adds several chart types (latency trends, backlog buckets, period comparisons); writing axes,
  tooltips, scaling and accessibility for each by hand is not a good use of time.
- **Chart.js or ECharts.** Draw on a canvas, so the chart isn't part of the page's structure for
  screen readers, and they need extra wrappers in React. Recharts renders SVG React components.

## Why this fits DevPulse

TypeScript catches API-shape mistakes at compile time, which matters because every screen is a
view of the backend's JSON. Vite produces hashed, self-contained assets that run under
`script-src 'self'` with no inline scripts. Recharts builds SVG through React and sets styles from
JavaScript rather than inline `style` attributes in HTML, which the CSP allows; this was a
requirement, and Milestone 12 verifies it in a real browser with zero CSP violations.

## Disadvantages

- Recharts adds roughly 100 KB gzipped to the bundle; Milestone 14 measures it and splits the chart
  code into a separately loaded chunk if needed.
- A single-page app needs its own handling of loading and error states, routing and URL state.

## Consequences

The frontend is built separately (`npm run build`) and its output is served by Spring Boot. The
chart colours remain the validated palette from Milestone 4.

## When to reconsider

If Recharts couldn't satisfy the CSP or accessibility requirements, fall back to hand-built SVG
components for the specific charts that fail.
