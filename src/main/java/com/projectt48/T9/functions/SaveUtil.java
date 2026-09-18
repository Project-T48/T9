package com.projectt48.T9.functions;

import com.google.gson.Gson;
import com.projectt48.T9.enums.CommonDir;
import com.projectt48.T9.enums.Length;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.records.DbCredentials;
import com.projectt48.logFacility.LogAPI;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Serializable;
import java.lang.reflect.Type;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

import static com.projectt48.T9.functions.PathUtil.getPath;


public class SaveUtil {
    // Utilisation de la nouvelle API Path pour la gestion des chemins
    private static final ConcurrentHashMap<Path, ReentrantReadWriteLock> fileLocks = new ConcurrentHashMap<>();
    private static final Gson GSON = new Gson(); // Réutilisation de l'instance Gson (Thread-safe)
    private static final String CHANNEL = LogChannel.globalLog.getValue();

    /** Les identifiants de base déjà lus ou créés : relus sur le disque à chaque connexion jusqu'ici. */
    private static final ConcurrentHashMap<String, DbCredentials> CREDENTIALS = new ConcurrentHashMap<>();
    private static final Object CREDENTIALS_LOCK = new Object();
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Génère le chemin d'accès au fichier de manière sécurisée et propre.
     */
    private static Path getFilePath(CommonDir key, String name) {
        return Paths.get(getPath(key, name + ".json")).toAbsolutePath().normalize();
    }

    /**
     * Récupère ou crée un verrou pour un fichier donné (Opération atomique).
     */
    private static ReentrantReadWriteLock getFileLock(Path path) {
        return fileLocks.computeIfAbsent(path, p -> new ReentrantReadWriteLock(true));
    }

    /**
     * Écrit un objet en JSON, par un fichier temporaire déplacé sur la cible, restreint à son
     * propriétaire avant le déplacement.
     *
     * @return vrai si l'objet est sur le disque
     */
    public static boolean writeObjectFormatJSON(CommonDir key, String name, Serializable object) {
        Path filePath = getFilePath(key, name);
        // On crée le chemin du fichier temporaire juste à côté (ex: config.json.tmp)
        Path tempFilePath = filePath.resolveSibling(filePath.getFileName().toString() + ".tmp");

        Lock writeLock = getFileLock(filePath).writeLock();

        writeLock.lock();
        try {
            // 1. Création des dossiers parents si nécessaire, restreints à leur propriétaire
            PathUtil.createDirectories(filePath.getParent());

            // 2. Écriture ISOLÉE dans le fichier temporaire (pas de TRUNCATE sur le vrai fichier)
            try (BufferedWriter writer = Files.newBufferedWriter(tempFilePath,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                GSON.toJson(object, writer);
            }
            // avant le déplacement : le fichier final n'est jamais lisible par tous, même un instant
            PathUtil.restrictToOwner(tempFilePath);

            // 3. Le Switch Atomique au niveau du Système d'Exploitation, ou un remplacement simple
            // là où le système de fichiers ne le propose pas
            try {
                Files.move(tempFilePath, filePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException notAtomic) {
                Files.move(tempFilePath, filePath, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;

        } catch (IOException e) {
            LogAPI.error(CHANNEL, "écriture de " + filePath + " en échec", e);

            // Nettoyage du fichier temporaire si l'écriture a échoué avant le move
            try {
                Files.deleteIfExists(tempFilePath);
            } catch (IOException ignored) {
            }
            return false;

        } finally {
            writeLock.unlock();
        }
    }

    public static Object readObjectFromModel(CommonDir key, String name, Type model) {
        Path filePath = getFilePath(key, name);
        Lock readLock = getFileLock(filePath).readLock();

        readLock.lock();
        try {
            if (Files.exists(filePath)) {
                try (BufferedReader reader = Files.newBufferedReader(filePath)) {
                    return GSON.fromJson(reader, model);
                }
            }
        } catch (IOException e) {
            LogAPI.error(CHANNEL, "lecture de " + filePath + " en échec", e);
        } finally {
            readLock.unlock();
        }
        return null;
    }

    public static void deleteObjectFormatJSON(CommonDir key, String name) {
        Path filePath = getFilePath(key, name);
        Lock writeLock = getFileLock(filePath).writeLock();

        // Il faut AUSSI verrouiller pour supprimer un fichier de manière concurrente
        writeLock.lock();
        try {
            Files.deleteIfExists(filePath);
        } catch (IOException e) {
            LogAPI.error(CHANNEL, "suppression de " + filePath + " en échec", e);
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * Les identifiants d'une base H2 : lus s'ils existent, créés sinon.
     *
     * <ul>
     *   <li><b>Une seule création.</b> La lecture et l'écriture se faisaient sous deux verrous
     *       distincts : deux premiers accès simultanés — moteur au démarrage, connexion T10, écran —
     *       créaient chacun des identifiants, la base était ouverte avec les uns, le fichier gardait les
     *       autres, et la base devenait illisible. Le tout se fait désormais sous un même verrou, puis
     *       les identifiants restent en mémoire.</li>
     *   <li><b>Jamais régénérés par-dessus un fichier existant.</b> Un fichier présent mais illisible
     *       arrête l'ouverture de la base au lieu de la rendre définitivement inaccessible.</li>
     *   <li><b>Jamais utilisés sans être enregistrés.</b> Une écriture échouée levait en silence ; la
     *       base aurait été créée avec un mot de passe perdu au redémarrage suivant.</li>
     *   <li><b>Lisibles par le seul propriétaire</b>, fichiers d'une version antérieure compris.</li>
     * </ul>
     */
    public static DbCredentials generatePasswordBase(CommonDir key, String dbName) {
        final String cacheKey = key.name() + "/" + dbName;
        final DbCredentials cached = CREDENTIALS.get(cacheKey);
        if (cached != null) return cached;

        synchronized (CREDENTIALS_LOCK) {
            final DbCredentials again = CREDENTIALS.get(cacheKey);
            if (again != null) return again;

            final Path file = getFilePath(key, dbName);
            DbCredentials credentials = (DbCredentials) readObjectFromModel(key, dbName, DbCredentials.class);

            if (credentials == null) {
                if (Files.exists(file)) {
                    throw new IllegalStateException("identifiants de base illisibles : " + file
                            + " — ils ne sont pas régénérés, la base existante deviendrait inaccessible");
                }
                final byte[] fileKey = new byte[32];
                RANDOM.nextBytes(fileKey);
                credentials = new DbCredentials(HexFormat.of().formatHex(fileKey), IdUtil.generate(Length.idLong));
                if (!writeObjectFormatJSON(key, dbName, credentials)) {
                    throw new IllegalStateException("identifiants de base non enregistrés : " + file);
                }
            } else {
                // un fichier écrit par une version précédente était lisible par tous les comptes locaux
                PathUtil.restrictToOwner(file);
            }

            CREDENTIALS.put(cacheKey, credentials);
            return credentials;
        }
    }
}
