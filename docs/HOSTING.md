# Hosting decision

| Platform | Cost and limits | Persistence, HTTPS and GitHub |
|---|---|---|
| Railway | Free tier has 512 MB RAM per service and 0.5 GB volumes. Hobby has a $5 monthly minimum credited toward usage and a 5 GB volume limit. Budget for both JVM and PostgreSQL usage. | Postgres volume, managed HTTPS, GitHub deployments. [Plans](https://docs.railway.com/pricing/plans) · [Volumes](https://docs.railway.com/volumes/reference) |
| Render | Free Postgres has 1 GB and expires after 30 days. Render illustrates a paid $14.50/month stack with $7 web compute, $6 database compute and 5 GB at $0.30/GB. [Example](https://render.com/hosting/web-apps) | Managed Postgres, automatic HTTPS and GitHub integration. Free web filesystem is ephemeral. [Pricing](https://render.com/pricing) · [Free limits](https://render.com/docs/free) |
| Hetzner VPS | CX23 is 2 vCPU, 4 GB RAM and 40 GB NVMe where available. The official regional page showed unavailable at review. Check the live regional monthly cap, IPv4, taxes and backup options before ordering. | Persistent disk, self-managed PostgreSQL, Caddy TLS and GitHub Actions build artifacts. [Cost-optimized plans](https://www.hetzner.com/cloud/cost-optimized/) |

## First public demo

Use a small VPS with 4 GB RAM if an operator can maintain it. This matches the existing Caddy and loopback production configuration and leaves memory for PostgreSQL. Railway is the managed alternative after validating proxy trust and bind settings in staging.

1. Obtain owner approval for the host, budget and publication. Build a versioned JAR from a reviewed commit with the configured JDK and Maven Wrapper.
2. Create a fresh isolated database with separate migration and runtime logins. Run the clean migrations and apply runtime grants as database owner. Import reviewed synthetic fixtures only and create individually provisioned demo credentials.
3. Follow [Deployment](DEPLOYMENT.md) for systemd, secrets, Caddy, firewall and certificate setup. Keep file endpoints disabled. Restrict initial access while verifying HTTPS and role boundaries.
4. Test the health endpoint and sign-in for all three roles. Verify cookie and proxy handling, restore a database archive into an isolated recovery database, and record target rollback artifacts.
5. Enable public access after acceptance. Keep monitoring, backups and rollback ownership assigned.
