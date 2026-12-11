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
 *   <li>Sinon, les ports de la liste {@code mutuelle.serveur.ports} (variable SERVER_PORTS)
 *       sont essayés dans l'ordre et le premier libre est retenu. Un poste où 8080 est déjà
 *       pris par un autre logiciel démarre donc l'API sur le port suivant au lieu d'échouer.</li>
 * </ol>
 *
 * Enregistré dans {@link com.mutuelle.api.ApiApplication#main}, il s'exécute une fois
 * application.properties et les variables d'environnement chargés.
 */
public class ChoixDuPort implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    static final String PROPRIETE_PORT_IMPOSE = "mutuelle.serveur.port-impose";
    static final String PROPRIETE_LISTE_PORTS = "mutuelle.serveur.ports";

    private static final Logger log = LoggerFactory.getLogger(ChoixDuPort.class);

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        ConfigurableEnvironment environnement = event.getEnvironment();

        String impose = premierNonVide(
                environnement.getProperty("server.port"),
                environnement.getProperty(PROPRIETE_PORT_IMPOSE));
        if (impose != null) {
            log.info("Port imposé par la configuration : {}", impose);
            fixerPort(environnement, impose);
            return;
        }

        List<Integer> candidats = lireListe(environnement.getProperty(PROPRIETE_LISTE_PORTS, "8080"));
        for (int port : candidats) {
            if (estLibre(port)) {
                if (port != candidats.get(0)) {
                    log.warn("Port(s) occupé(s) avant {} dans la liste {} : l'API écoutera sur {}",
                            port, candidats, port);
                }
                fixerPort(environnement, String.valueOf(port));
                return;
            }
        }
        throw new IllegalStateException("Aucun port libre parmi " + candidats
                + " : libérez l'un d'eux ou complétez SERVER_PORTS dans le fichier .env");
    }

    private static void fixerPort(ConfigurableEnvironment environnement, String port) {
        environnement.getPropertySources()
                .addFirst(new MapPropertySource("portChoisi", Map.of("server.port", port)));
    }

    /** Lit « 8080, 8090,8091 » en ignorant les valeurs qui ne sont pas des ports valides. */
    static List<Integer> lireListe(String valeur) {
        List<Integer> ports = new ArrayList<>();
        for (String morceau : valeur.split(",")) {
            String texte = morceau.trim();
            if (texte.isEmpty()) {
                continue;
            }
            try {
                int port = Integer.parseInt(texte);
                if (port > 0 && port <= 65535) {
                    ports.add(port);
                    continue;
                }
            } catch (NumberFormatException ignore) {
                // signalé juste en dessous
            }
            log.warn("Valeur ignorée dans {} : « {} » n'est pas un port valide", PROPRIETE_LISTE_PORTS, texte);
        }
        if (ports.isEmpty()) {
            throw new IllegalStateException(PROPRIETE_LISTE_PORTS + " ne contient aucun port valide : « " + valeur + " »");
        }
        return ports;
    }

    /**
     * Un port est libre si l'on peut s'y attacher sur toutes les interfaces, comme le fera Tomcat.
     * Comme Tomcat, l'essai accepte un port dont les anciennes connexions se terminent
     * (état TIME_WAIT après un redémarrage rapide) : sous Linux et macOS, cette option n'autorise
     * jamais à prendre un port déjà en écoute. Sous Windows elle le permettrait : elle y reste coupée.
     */
    static boolean estLibre(int port) {
        try (ServerSocket essai = new ServerSocket()) {
            essai.setReuseAddress(!System.getProperty("os.name", "").toLowerCase().contains("win"));
            essai.bind(new InetSocketAddress(port));
            return true;
        } catch (IOException occupe) {
            return false;
        }
    }

    private static String premierNonVide(String... valeurs) {
        for (String valeur : valeurs) {
            if (StringUtils.hasText(valeur)) {
                return valeur.trim();
            }
        }
        return null;
    }
}
