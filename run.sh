#!/bin/sh
# Arranca la app en local con el perfil demo, desde cualquier terminal.
# Fija Java 21 (el predeterminado de este Mac es 17) y crea un secreto JWT si no hay uno.
set -e
cd "$(dirname "$0")"
JAVA_HOME=$(/usr/libexec/java_home -v 21)
JWT_SECRET=${JWT_SECRET:-$(openssl rand -base64 32)}
DEMO_PASSWORD=${DEMO_PASSWORD:-$(openssl rand -hex 12)}
export JAVA_HOME JWT_SECRET DEMO_PASSWORD
echo "Clave del usuario demo: $DEMO_PASSWORD (solo se crea la primera vez)"
exec ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo "$@"
