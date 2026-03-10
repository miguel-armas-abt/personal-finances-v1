> #### Prerrequisitos:
> - GraalVM 25
> - Maven 3.9.16+
> - GitHub Personal Access Token (PAT) con `read:packages`

## ▶️ Local

1. Generar el par de claves JWT y completar las [variables de entorno](.env).

   ```bash
   (
     set -e -o pipefail
     pem=$(openssl genpkey -quiet -algorithm RSA -pkeyopt rsa_keygen_bits:2048)
     private_key=$(printf '%s\n' "$pem" | sed '/^-----/d' | tr -d '[:space:]')
     public_key=$(printf '%s\n' "$pem" | openssl pkey -pubout -outform DER | openssl base64 -A)
     printf 'SMALLRYE_JWT_SIGN_KEY=%s\nMP_JWT_VERIFY_PUBLICKEY=%s\n' "$private_key" "$public_key"
   )
   ```

2. Cargar los [scripts](./resources/scripts) con `mongosh`.

3. Cargar GITHUB_TOKEN en la sesión.

   ```bash
   read -rsp 'GITHUB_TOKEN: ' GITHUB_TOKEN; printf '\n'
   export GITHUB_TOKEN
   ```

4. Ejecutar

   - Ejecutar perfil dev.
   
      ```bash
      ./mvnw -B -s .mvn/settings.xml quarkus:dev
      ```

   - Empaquetar para JVM y ejecutar el JAR.

      ```bash
      ./mvnw -B -s .mvn/settings.xml package
     java -jar target/quarkus-app/quarkus-run.jar
      ```

   - Generar ejecutable nativo para el sistema local y ejecutar.
   
      ```bash
      ./mvnw -B -s .mvn/settings.xml clean package -Pnative -Dquarkus.native.container-build=false -DskipTests
     ./target/personal-finances-v1-1.0.0-SNAPSHOT-runner.exe
      ```

## ▶️ Podman

1. Ingresar a podman machine y acceder al repositorio.

   ```bash
   podman machine ssh
   cd /mnt/c/dev-workspace/personal-finances-workspace/personal-finances-v1
   ```

2. Cargar `GITHUB_TOKEN` y construir la imagen nativa Linux.

   ```bash
   podman build --platform linux/amd64 \
     --ignorefile docker/.dockerignore \
     --secret=id=github_token,src=GITHUB_TOKEN,type=env \
     -f docker/Dockerfile.vercel -t personal-finances-v1:v1.0.0 .
   ```

3. Ejecutar el contenedor con `.env`.

   ```bash
   podman run --rm --env-file .env -p 8080:8080 personal-finances-v1:v1.0.0
   ```

## ▶️ Serverless

### Configuración

> Estos pasos solo aplican durante la creación del proyecto en Vercel.

1. Iniciar sesión en Vercel y crear el proyecto si hace falta.

   ```bash
   TEAM_SLUG='replace here the value of <team-slug>' # vercel.com/<team-slug>
   npx --yes vercel@68.6.0 login
   npx --yes vercel@68.6.0 project create personal-finances-v1 --scope "$TEAM_SLUG"
   ```
   
   - Habilitar **Settings → Functions → Fluid Compute**
   - Mantener **Settings → Git** sin repositorio.


2. Crear la política OIDC del registro.

   ```bash
   npx --yes vercel@68.6.0 oidc-policies create \
     --scope "$TEAM_SLUG" --app vercel-container-registry \
     --name personal-finances-github-actions \
     --issuer https://token.actions.githubusercontent.com \
     --claim aud=https://github.com/miguel-armas-abt \
     --claim repository=miguel-armas-abt/personal-finances-v1 \
     --claim ref=refs/heads/main --access read-write --project personal-finances-v1
   ```

3. Configurar variables y secretos para el despliegue en GitHub (**GitHub → Settings → Secrets and variables → Actions**).


   | Tipo     | Configuración         | Descripción            |
   |----------|-----------------------|------------------------|
   | Variable | `VERCEL_ORG_ID`       | Team ID                |
   | Variable | `VERCEL_PROJECT_ID`   | Project ID             |
   | Variable | `VERCEL_TEAM_SLUG`    | Team Slug              |
   | Variable | `VERCEL_PROJECT_SLUG` | `personal-finances-v1` |
   | Secrets  | `GH_PACKAGES_TOKEN`   | GitHub PAT             |
   | Secrets  | `VERCEL_TOKEN`        | Token de Vercel        |

4. Configurar variables y secretos de la app en Vercel (**Vercel → Environment Variables**) para **Preview** y **Production**.

### Despliegue CI/CD

1. Abrir **GitHub → Actions → Deploy → Run workflow** en `main`.
2. Primer despliegue — ejecutar `publish` y luego `production` con el `image_digest` del resumen.
3. Siguientes despliegues — ejecutar `preview`, probar la URL del resumen y ejecutar `production` con el mismo `image_digest`.