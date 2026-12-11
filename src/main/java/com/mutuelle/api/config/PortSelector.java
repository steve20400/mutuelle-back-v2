package com.mutuelle.api.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Choisit le port d'écoute de l'API avant le démarrage du serveur web.
 *
 * <ol>
 *   <li>Un port imposé (variable PORT de l'hébergeur, ou server.port / SERVER_PORT donné
 *       explicitement) est utilisé tel quel : c'est l'hébergeur qui décide.</li>
 *   <li>Sinon, les ports de la liste {@code app.server.ports} (variable SERVER_PORTS)
 *       sont essayés dans l'ordre et le premier libre est retenu. Un poste où 8080 est déjà
 *       pris par un autre logiciel démarre donc l'API sur le port suivant au lieu d'échouer.</li>
 * </ol>
 *
 * Enregistré dans {@link com.mutuelle.api.ApiApplication#main}, il s'exécute une fois
 * application.properties et les variables d'environnement chargés.
 */
public class PortSelector implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    static final String FIXED_PORT_PROPERTY = "app.server.fixed-port";
    static final String PORT_LIST_PROPERTY = "app.server.ports";

    private static final Logger log = LoggerFactory.getLogger(PortSelector.class);

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        ConfigurableEnvironment environment = event.getEnvironment();

        String fixedPort = firstNonBlank(
                environment.getProperty("server.port"),
                environment.getProperty(FIXED_PORT_PROPERTY));
        if (fixedPort != null) {
            log.info("Port imposé par la configuration : {}", fixedPort);
            usePort(environment, fixedPort);
            return;
        }

        List<Integer> candidates = parsePorts(environment.getProperty(PORT_LIST_PROPERTY, "8080"));
        for (int port : candidates) {
            if (isFree(port)) {
                if (port != candidates.get(0)) {
                    log.warn("Port(s) occupé(s) avant {} dans la liste {} : l'API écoutera sur {}",
                            port, candidates, port);
                }
                usePort(environment, String.valueOf(port));
                return;
            }
        }
        throw new IllegalStateException("Aucun port libre parmi " + candidates
                + " : libérez l'un d'eux ou complétez SERVER_PORTS dans le fichier .env");
    }

    private static void usePort(ConfigurableEnvironment environment, String port) {
        environment.getPropertySources()
                .addFirst(new MapPropertySource("selectedPort", Map.of("server.port", port)));
    }

    /** Lit « 8080, 8090,8091 » en ignorant les valeurs qui ne sont pas des ports valides. */
    static List<Integer> parsePorts(String value) {
        List<Integer> ports = new ArrayList<>();
        for (String part : value.split(",")) {
            String text = part.trim();
            if (text.isEmpty()) {
                continue;
            }
            try {
                int port = Integer.parseInt(text);
                if (port > 0 && port <= 65535) {
                    ports.add(port);
                    continue;
                }
            } catch (NumberFormatException ignored) {
                // signalé juste en dessous
            }
            log.warn("Valeur ignorée dans {} : « {} » n'est pas un port valide", PORT_LIST_PROPERTY, text);
        }
        if (ports.isEmpty()) {
            throw new IllegalStateException(PORT_LIST_PROPERTY + " ne contient aucun port valide : « " + value + " »");
        }
        return ports;
    }

    /**
     * Un port est libre si l'on peut s'y attacher sur toutes les interfaces, comme le fera Tomcat.
     * Comme Tomcat, l'essai accepte un port dont les anciennes connexions se terminent
     * (état TIME_WAIT après un redémarrage rapide) : sous Linux et macOS, cette option n'autorise
     * jamais à prendre un port déjà en écoute. Sous Windows elle le permettrait : elle y reste coupée.
     */
    static boolean isFree(int port) {
        try (ServerSocket probe = new ServerSocket()) {
            probe.setReuseAddress(!System.getProperty("os.name", "").toLowerCase().contains("win"));
            probe.bind(new InetSocketAddress(port));
            return true;
        } catch (IOException busy) {
            return false;
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }
}
