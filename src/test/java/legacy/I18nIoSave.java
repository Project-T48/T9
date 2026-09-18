package legacy;

import java.io.Serializable;

public class I18nIoSave implements Serializable {
    String urlBase = "";
    String urlDir = "";
    String nameFile = "";
    String languageAcess = "";
    String extension = ".json";

    public String getExtension() {
        return extension;
    }

    public void setExtension(String extension) {
        this.extension = extension;
    }

    public String getUrlBase() {
        return urlBase;
    }

    public void setUrlBase(String urlBase) {
        this.urlBase = urlBase;
    }

    public String getUrlDir() {
        return urlDir;
    }

    public void setUrlDir(String urlDir) {
        this.urlDir = urlDir;
    }

    public String getNameFile() {
        return nameFile;
    }

    public void setNameFile(String nameFile) {
        this.nameFile = nameFile;
    }

    public String getLanguageAcess() {
        return languageAcess;
    }

    public void setLanguageAcess(String languageAcess) {
        this.languageAcess = languageAcess;
    }
}
