package io.github.miguelarmasabt.commons.config.reflection;

import com.google.api.client.auth.openidconnect.IdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.json.webtoken.JsonWebSignature;
import com.google.api.client.json.webtoken.JsonWebToken;
import io.quarkus.runtime.annotations.RegisterForReflection;

//POJOs not referenced by JPA entities or JAX-RS endpoints
@RegisterForReflection(targets = {
    //Google API
    GoogleIdToken.Payload.class,
    IdToken.Payload.class,
    JsonWebSignature.Header.class,
    JsonWebToken.Header.class,
    JsonWebToken.Payload.class,
})
public class ThirdPartyReflectionConfig {
}
