Reemplazar los siguientes valores donde corresponda:

| variable          | valor                                            |
|-------------------|--------------------------------------------------|
| `<APP_JAR>`       | `personal-finances-v1-1.0-SNAPSHOT-runner.jar`   |
| `<PACKAGE_TYPE>`  | `fast-jar`, `uber-jar` o `mutable-jar`           |
| `<APP_NATIVE>`    | `personal-finances-v1-1.0-SNAPSHOT-runner.exe`   |
| `<APP_IMAGE>`     | `miguelarmasabt/personal-finances:v1.0.1`        |
| `<APP_CONTAINER>` | `personal-finances-v1`                           |
| `<APP_PORTS>`     | `8080:8080`                                      |

---



---

## ▶️ Local

1. Descargar [commons-quarkus-parent](https://github.com/miguel-armas-abt/commons-quarkus-parent) desde GitHub Packages.

```sh
# Set GitHub token in session
read -rsp "GitHub token: " GITHUB_PACKAGES_TOKEN; export GITHUB_PACKAGES_TOKEN; echo

# Build and download dependencies 
./mvnw -B -U -s .mvn/settings.xml dependency:go-offline

# Remove the GitHub Token from session
unset GITHUB_PACKAGES_TOKEN
```

2. Configurar las [variables de entorno](./.env) en el IDE. Usa el ID OAuth de tipo **Aplicación web** de Google Cloud en `GOOGLE_WEB_CLIENT_ID`. Debe coincidir con el valor de la app móvil, ya que aquí se valida la audiencia del token.
3. Ejecutar [scripts de inicialización de base de datos](resources/scripts/mongosh-generator).
4. Ejecutar aplicación

> #### `🟢 Opción 1` Ejecutar perfil dev
>
> ```shell
> mvn clean compile quarkus:dev
> ```

> #### `🟢 Opción 2` Ejecutar con JVM
> ```shell
> mvn clean package -Dquarkus.package.type=<PACKAGE_TYPE>
> java -jar target/<APP_JAR>
> ```

> #### `🟢 Opción 3` Ejecutar imagen nativa
> Para pruebas locales, desactivar la propiedad `quarkus.native.container-build` en el `pom.xml`
> ```sh
> mvn clean package -Pnative
> ./target/<APP_NATIVE>
> ```

---

## ▶️ Docker

1. Crear imagen

> #### `🟢 Opción 1` JVM
> ```shell
> docker build -t <APP_IMAGE> -f ./docker/Dockerfile.jvm .
> ```

> #### `🟢 Opción 2` Imagen nativa
> ```shell
> docker build -t <APP_IMAGE> -f ./docker/Dockerfile.native .
> ```

2. Crear red

```shell
docker network create --driver bridge common-network
```

3. Ejecutar contenedor

```shell
docker run --rm -p <APP_PORTS> --env-file ./variables.env --name <APP_CONTAINER> --network common-network <APP_IMAGE>
```

---

## ▶️ Kubernetes

1. Encender Minikube

```shell
docker context use default
minikube start
```

2. Crear imagen dentro del clúster

```shell
eval $(minikube docker-env --shell bash)
docker build -t <APP_IMAGE> -f ./docker/Dockerfile.native .
```

3. Crear namespace y aplicar manifiestos

```shell
kubectl create namespace demo
kubectl apply -f ./k8s.yaml -n demo
```

4. Eliminar orquestación

```shell
kubectl delete -f ./k8s.yaml -n demo
```

5. Port-forward

```shell
kubectl port-forward <POD_ID> <APP_PORTS> -n demo
```