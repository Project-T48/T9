package legacy;

import com.google.gson.Gson;
import com.google.gson.JsonIOException;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;
import com.projectt48.T9.enums.CommonDir;
import com.projectt48.T9.enums.VersionType;
import com.projectt48.T9.enums.InternalString;
import com.projectt48.T9.functions.WaitExecutorService;
import com.projectt48.T9.projectfiles.ProjectFiles;
import jakarta.validation.constraints.NotNull;

import java.io.*;
import java.net.*;
import java.util.ArrayList;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;


public class InternalJavaSqlCall {

    private static final Gson gson = new Gson();

    public static ArrayList<I18nEntry> internaliseByModel(String name, Locale locale) {
        ArrayList<I18nEntry> menus = new ArrayList<>();
        File f = new File(ProjectFiles.project().getPath(CommonDir.i8nDir, name + locale + ".json"));

        if (!f.getParentFile().exists()) {
            f.getParentFile().mkdirs();
        }

        // Utilisation du try-with-resources pour fermer automatiquement le FileReader
        try (FileReader reader = new FileReader(f)) {
            menus = gson.fromJson(reader, new TypeToken<ArrayList<I18nEntry>>() {
            }.getType());
        } catch (JsonIOException | JsonSyntaxException | IOException e) {
            e.printStackTrace();
        }
        return menus;
    }

    public static ResourceBundle internaliseByProp(String nameOfProp, Locale locale) throws MalformedURLException {
        File f = new File(ProjectFiles.project().getPath(CommonDir.i8nDir, null));
        if (!f.exists()) {
            f.mkdirs();
        }
        URL[] urls = {f.toURI().toURL()};
        ClassLoader loader = new URLClassLoader(urls);
        return ResourceBundle.getBundle(nameOfProp, locale, loader);
    }

    private static File saveListResource(@NotNull String nameFile) {
        try {
            String urls = InternalString.selectI18n.getValue() + nameFile + ".json";
            File f = new File(ProjectFiles.project().getPath(CommonDir.i8nDir, nameFile + ".json"));

            if (!f.getParentFile().exists()) {
                f.getParentFile().mkdirs();
            }
            System.out.println(urls);
            URL url = URI.create(urls).toURL();
            HttpURLConnection httpConn = (HttpURLConnection) url.openConnection();
            httpConn.setRequestProperty("Accept-Charset", "UTF-8");
            httpConn.setUseCaches(false);
            httpConn.setDoOutput(false);
            httpConn.setDoInput(true);
            httpConn.setRequestProperty("User-Agent", VersionType.beta.getValue());

            if (httpConn.getResponseCode() < 300) {
                // Utilisation de transferTo (Java 9+) pour copier directement le flux vers le fichier
                try (InputStream is = httpConn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(f)) {
                    is.transferTo(fos);
                }
                return f;
            } else {
                String.valueOf(httpConn.getResponseCode());
                return null;
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public static void downloadResource(boolean reload, @NotNull String nameFile) {
        File f = new File(ProjectFiles.project().getPath(CommonDir.i8nDir, nameFile + ".json"));
        if (!f.getParentFile().exists() || !f.exists() || reload) {
            f = saveListResource(nameFile);
            if (f == null || !f.exists()) return;
        }

        try (FileReader reader = new FileReader(f)) {
            ArrayList<ListStaticContent> listRead = gson.fromJson(reader, new TypeToken<ArrayList<ListStaticContent>>() {
            }.getType());

            if (listRead == null || listRead.isEmpty()) return;

            // Utilisation d'un seul Pool de Threads fixe pour éviter la surconsommation de ressources
            int totalThreads = Math.min(listRead.size() * 2, 20);
            ExecutorService executor = Executors.newFixedThreadPool(totalThreads);

            for (ListStaticContent item : listRead) {

                executor.execute(() -> {
                    try {
                        String pseudoName = item.getNameFile() + item.getExtension();
                        String urlsListRead = item.getUrlBase() + item.getUrlDir() + pseudoName;

                        File fListRead = new File(ProjectFiles.project().getPath(CommonDir.resourceDir, item.getDirFile() + pseudoName));
                        if (!fListRead.getParentFile().exists()) {
                            fListRead.getParentFile().mkdirs();
                        }

                        URL urlListRead = new URI(urlsListRead).toURL();
                        HttpURLConnection httpConnListRead = (HttpURLConnection) urlListRead.openConnection();
                        httpConnListRead.setRequestProperty("Accept-Charset", "UTF-8");
                        httpConnListRead.setUseCaches(false);
                        httpConnListRead.setDoOutput(false);
                        httpConnListRead.setDoInput(true);
                        httpConnListRead.setRequestProperty("User-Agent", VersionType.beta.getValue());

                        if (httpConnListRead.getResponseCode() < 300) {
                            try (InputStream is = httpConnListRead.getInputStream();
                                 FileOutputStream fos = new FileOutputStream(fListRead)) {
                                is.transferTo(fos);
                            }
                        } else {
                            System.err.println("HTTP Error " + httpConnListRead.getResponseCode() + " for URL: " + urlsListRead);
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                });
            }

            // Arrêt propre de l'executor unique
            executor.shutdown();
            new WaitExecutorService().awaitTerminationAfterShutdown(executor);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }


    public static void downloadI18N(boolean reload, @NotNull String nameFile) {
        File f = new File(ProjectFiles.project().getPath(CommonDir.i8nDir, nameFile + ".json"));
        if (!f.getParentFile().exists() || !f.exists() || reload) {
            f = saveListResource(nameFile);
            if (f == null || !f.exists()) return;
        }

        try (FileReader reader = new FileReader(f)) {
            ArrayList<I18nIoSave> listRead = gson.fromJson(reader, new TypeToken<ArrayList<I18nIoSave>>() {
            }.getType());

            if (listRead == null || listRead.isEmpty()) return;

            // Utilisation d'un seul Pool de Threads fixe pour éviter la surconsommation de ressources
            int totalThreads = Math.min(listRead.size() * 2, 20);
            ExecutorService executor = Executors.newFixedThreadPool(totalThreads);

            for (I18nIoSave item : listRead) {
                String[] arrayI18N = item.getLanguageAcess().split(",");

                for (String i18nCode : arrayI18N) {
                    executor.execute(() -> {
                        try {
                            String pseudoName = item.getNameFile() + i18nCode + item.getExtension();
                            String urlsListRead = item.getUrlBase() + item.getUrlDir() + pseudoName;

                            File fListRead = new File(ProjectFiles.project().getPath(CommonDir.i8nDir, pseudoName));
                            if (!fListRead.getParentFile().exists()) {
                                fListRead.getParentFile().mkdirs();
                            }

                            URL urlListRead = new URI(urlsListRead).toURL();
                            HttpURLConnection httpConnListRead = (HttpURLConnection) urlListRead.openConnection();
                            httpConnListRead.setRequestProperty("Accept-Charset", "UTF-8");
                            httpConnListRead.setUseCaches(false);
                            httpConnListRead.setDoOutput(false);
                            httpConnListRead.setDoInput(true);
                            httpConnListRead.setRequestProperty("User-Agent", VersionType.beta.getValue());

                            if (httpConnListRead.getResponseCode() < 300) {
                                try (InputStream is = httpConnListRead.getInputStream();
                                     FileOutputStream fos = new FileOutputStream(fListRead)) {
                                    is.transferTo(fos);
                                }
                            } else {
                                System.err.println("HTTP Error " + httpConnListRead.getResponseCode() + " for URL: " + urlsListRead);
                            }
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    });
                }
            }

            // Arrêt propre de l'executor unique
            executor.shutdown();
            new WaitExecutorService().awaitTerminationAfterShutdown(executor);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}