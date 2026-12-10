# 0001: Initial module-path runtime

AI-generated educational example. Not production software.

Spring Boot 4.0.9 and its dependency set are run as ordinary jars, including
automatic modules. The launcher resolves all jars on the module path; a
launch without this resolution failed to find `org.apache.commons.logging`.
We use interface-based transactional proxies because the default subclass
proxy could not define a class in the platform module without a broad JDK
opening. The solution uses no `ALL-UNNAMED` opening.

H2 is pinned to 2.3.232, since Flyway 11.14.1 warned that Spring Boot's
managed 2.4.240 was newer than the H2 version it had verified. The module-path
subprocess test exercises Flyway, the template, Bootstrap, session, CSRF and
H2 restart persistence. The selected versions are not a guarantee of
production compatibility.
