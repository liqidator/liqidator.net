# Our Keycloak (TECHNOLOGY-027): the official image plus our extension with its themes. It contains no realm and no secret.
# Built from backend/keycloak/extension/build/image: run `./backend/gradlew -p backend :keycloak:extension:image` first.
# The version must equal `keycloak` in backend/gradle/libs.versions.toml.
FROM quay.io/keycloak/keycloak@sha256:d6fa62cdbf02f731d58ecc23d26dc90d3696a7bd839d6452189ad19b454bb165
# 26.8.4
# The name people see, inserted by the Gradle task; the realm file refers to it.
ENV PRODUCT_NAME="@productName@"
COPY --chown=1000:0 extension.jar /opt/keycloak/providers/
# Passwords the realm refuses. From SecLists (MIT), "100k-most-used-passwords-NCSC.txt", those with 12 characters or more and without email addresses.
COPY --chown=1000:0 common-passwords.txt /opt/keycloak/data/password-blacklists/
