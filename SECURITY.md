# Security Policy

## Supported Versions

Security fixes are applied to the active `main` branch (`7.3.0`). Older game-version branches and unmaintained releases do not receive security updates.

| Version / Branch | Supported |
| ---------------- | --------- |
| `7.3.0` (`main`) | Yes       |
| `< 7.3.0`        | No        |

## Reporting a Vulnerability / 报告安全漏洞

**Please do not report security vulnerabilities through public GitHub Issues or Discussions.**

If you discover a security issue (for example, WebConsole / HTTP dispatch authentication bypass, arbitrary file read/write, remote code execution, privilege escalation, or credential exposure):

1. Report it privately using **[GitHub Private Vulnerability Reporting](https://github.com/MeChen618/AstaPS/security/advisories/new)**.
2. Include as much detail as possible to help reproduce and assess the issue:
   - Affected endpoint, packet handler, command, or configuration option
   - Steps to reproduce or a minimal proof of concept
   - Server version / commit hash and relevant configuration flags
   - Potential impact and any suggested mitigation

Maintainers will review private reports, coordinate a fix before public disclosure, and credit reporters if desired.

## Deployment Note

AstaPS is designed for local or private research and preservation servers. If you expose HTTP/dispatch or WebConsole endpoints beyond `127.0.0.1`, review `config.json` carefully, keep authentication enabled, and restrict network access with a firewall or reverse proxy.
