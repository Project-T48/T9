package com.projectt48.T9.functions;

import com.projectt48.T9.enums.CommonDir;
import com.projectt48.T9.enums.Length;
import com.projectt48.T9.projectfiles.ProjectFiles;
import com.projectt48.T9.projectfiles.ProjectFilesException;
import com.projectt48.T9.records.DbCredentials;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;

/** Les identifiants de la base H2 chiffrée : créés une fois, puis relus. */
public final class DbCredentialFile {

    private static final ConcurrentHashMap<String, DbCredentials> CREDENTIALS = new ConcurrentHashMap<>();
    private static final Object CREDENTIALS_LOCK = new Object();
    private static final SecureRandom RANDOM = new SecureRandom();

    private DbCredentialFile() {
    }

    /**
     * Gardés en mémoire : une connexion les demande à chaque ouverture.
     *
     * @throws IllegalStateException s'ils sont là mais illisibles, ouverts à d'autres que le compte de T9, ou n'ont
     * pas pu être enregistrés : en créer d'autres rendrait la base existante inaccessible
     */
    public static DbCredentials ensure(CommonDir key, String dbName) {
        final String cacheKey = key.name() + "/" + dbName;
        final DbCredentials cached = CREDENTIALS.get(cacheKey);
        if (cached != null) return cached;

        synchronized (CREDENTIALS_LOCK) {
            final DbCredentials again = CREDENTIALS.get(cacheKey);
            if (again != null) return again;

            final DbCredentials credentials;
            try {
                credentials = ProjectFiles.project().secrets().readOrCreate(key, dbName, DbCredentials.class, () -> {
                    final byte[] fileKey = new byte[32];
                    RANDOM.nextBytes(fileKey);
                    return new DbCredentials(HexFormat.of().formatHex(fileKey), IdUtil.generate(Length.idLong));
                });
            } catch (ProjectFilesException e) {
                throw new IllegalStateException("identifiants de base inutilisables : " + e.getMessage()
                        + " — ils ne sont pas régénérés, la base existante deviendrait inaccessible", e);
            }

            CREDENTIALS.put(cacheKey, credentials);
            return credentials;
        }
    }
}
