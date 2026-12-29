# Week 8 — Release and Deployment

## Goal

Produce a reproducible Productivity OS release with application packaging,
automated verification, deployment documentation, and a recorded demo.

## Starting baseline

| Item | State |
|---|---|
| Application source | Commit `5c1bfc7` |
| Maven verification | Passed |
| PostgreSQL Compose service | Implemented |
| Nexus dashboard | Implemented and manually confirmed |
| External MCP invocation | Manually confirmed |
| RRF ranking | Manually confirmed |
| ONNX ranking | Manually confirmed |
| Application container | Planned |
| Full application Compose | Planned |
| GitHub Actions | Planned |
| Release deployment | Planned |
| Release screenshots | Planned |

## Recorded Maven verification

Command

```powershell
.\mvnw.cmd clean verify