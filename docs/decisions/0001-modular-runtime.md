<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# 0001: Initial module-path runtime

AI-generated educational example. Not production software.

Spring Boot 4.2.0 and its dependency set are run as ordinary jars, including
automatic modules. The launcher resolves all jars on the module path; a
launch without this resolution failed to find `org.apache.commons.logging`.
We use interface-based transactional proxies because the default subclass
proxy could not define a class in the platform module without a broad JDK
opening. The solution uses no `ALL-UNNAMED` opening.

H2 is pinned to 2.5.252 with Spring Boot-managed Flyway 12.11.0. The
module-path subprocess test exercises Flyway, the template, Bootstrap, session,
CSRF and H2 restart persistence. JaCoCo is pinned consistently to 0.8.16 for
the Maven plugin and core library. The selected versions are not a guarantee
of production compatibility.
