package com.simesa.backend.config;

import org.apache.catalina.connector.Connector;
import org.apache.coyote.http11.AbstractHttp11Protocol;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Configuración del servidor web para el perfil «prod» (RNF de despliegue LAN).
 * <p>
 * Spring Boot no permite por properties activar SSL solo si un archivo existe,
 * por lo que este customizer decide en arranque:
 * <ul>
 *   <li>Si el keystore PKCS12 ({@code simesa.ssl.keystore}, por defecto
 *       {@code ../.certs/simesa.p12}, configurable) existe → el servidor escucha
 *       HTTPS en el puerto 8443 con ese certificado.</li>
 *   <li>Si no existe → fallback documentado: HTTP en el puerto 8080
 *       ({@code server.port} de {@code application.properties}).</li>
 * </ul>
 * En ambos casos el bind es {@code 0.0.0.0} (LAN) según {@code server.address}.
 */
@Configuration
@Profile("prod")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ProdServerConfig {

    private static final Logger log = LoggerFactory.getLogger(ProdServerConfig.class);

    /** Ruta del keystore PKCS12 (relativa al directorio de trabajo del JAR). */
    @Value("${simesa.ssl.keystore:../.certs/simesa.p12}")
    private String keystorePath;

    /** Contraseña del keystore (documentada en deploy/LEEME-DESPLIEGUE.txt). */
    @Value("${simesa.ssl.keystore-password:simesa-8443}")
    private String keystorePassword;

    /** Alias del certificado dentro del keystore. */
    @Value("${simesa.ssl.keystore-alias:simesa}")
    private String keystoreAlias;

    /** Puerto HTTPS cuando hay keystore disponible. */
    @Value("${simesa.ssl.port:8443}")
    private int httpsPort;

    /**
     * Personaliza la fábrica de Tomcat: HTTPS 8443 si hay keystore, HTTP 8080 si no.
     */
    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> prodServerCustomizer() {
        return factory -> {
            Path keystore = Paths.get(keystorePath).toAbsolutePath().normalize();
            if (Files.isRegularFile(keystore)) {
                final String keystoreFile = keystore.toString();
                factory.setPort(httpsPort);
                factory.addConnectorCustomizers(connector -> enableHttps(connector, keystoreFile));
                log.info("Perfil prod: HTTPS activado en puerto {} (keystore: {})", httpsPort, keystoreFile);
            } else {
                log.warn("Perfil prod: keystore no encontrado en {}. Fallback documentado: HTTP en puerto {}.",
                        keystore, factory.getPort());
            }
        };
    }

    /**
     * Habilita el conector HTTPS de Tomcat con el keystore PKCS12 portable.
     */
    private void enableHttps(Connector connector, String keystoreFile) {
        connector.setSecure(true);
        connector.setScheme("https");
        connector.setProperty("SSLEnabled", "true");

        AbstractHttp11Protocol<?> protocol = (AbstractHttp11Protocol<?>) connector.getProtocolHandler();
        SSLHostConfig sslConfig = new SSLHostConfig();
        // TLS 1.2 y 1.3 (sintaxis aditiva de Tomcat).
        sslConfig.setProtocols("+TLSv1.2,+TLSv1.3");
        SSLHostConfigCertificate certificate =
                new SSLHostConfigCertificate(sslConfig, SSLHostConfigCertificate.Type.UNDEFINED);
        certificate.setCertificateKeystoreFile(keystoreFile);
        certificate.setCertificateKeystorePassword(keystorePassword);
        certificate.setCertificateKeystoreType("PKCS12");
        certificate.setCertificateKeyAlias(keystoreAlias);
        sslConfig.addCertificate(certificate);
        protocol.addSslHostConfig(sslConfig);
    }
}
