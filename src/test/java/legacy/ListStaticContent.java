package legacy;

import java.io.Serializable;

public class ListStaticContent implements Serializable {
    String urlBase = "";
    String urlDir = "";
    String dirFile = "";
    String nameFile = "";
    String extension = ".css";

    public String getDirFile() {
        return dirFile;
    }

    public void setDirFile(String dirFile) {
        this.dirFile = dirFile;
    }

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


}
