package bertil.agent.utils;

import bertil.agent.exceptions.BackendException;
import bertil.agent.log.LogService;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;

// Our facade around commons-io for reading and writing files; it keeps general-purpose methods even when nothing calls them yet.
// TODO: turn it into a FileService that is passed in through constructors, like the other services
public abstract class FileUtil {

    public static String readFileAsString(String file) throws BackendException {
        return readFileAsString(new File(file));
    }

    public static String readFileAsString(File file) throws BackendException {
        try {
            return FileUtils.readFileToString(file, StandardCharsets.UTF_8.name());
        } catch (IOException exception) {
            throw new BackendException(exception);
        }
    }

    public static byte[] readFileToByteArray(File file) throws BackendException {
        try {
            return FileUtils.readFileToByteArray(file);
        } catch (Throwable t) {
            throw new BackendException(t, Map.of(
                    "file", file.toString()
            ));
        }
    }

    public static InputStream openInputStream(File file) throws BackendException {
        try {
            return FileUtils.openInputStream(file);
        } catch (IOException exception) {
            throw new BackendException(exception);
        }
    }

    public static void writeFile(String filename, String data) throws BackendException {
        File file = new File(filename);
        writeFile(file, data);
    }

    public static void writeFile(File file, String data) throws BackendException {
        try {
            FileUtils.writeStringToFile(file, data, StandardCharsets.UTF_8.name());
        } catch (IOException exception) {
            throw new BackendException(exception);
        }
    }

    public static void appendFile(String filename, String data) throws BackendException {
        File file = new File(filename);
        appendFile(file, data);
    }

    public static void appendFile(File file, String data) throws BackendException {
        try {
            FileUtils.writeStringToFile(file, data, StandardCharsets.UTF_8.name(), true);
        } catch (IOException exception) {
            throw new BackendException(exception);
        }
    }

    public static void writeFile(String filename, byte[] data) throws BackendException {
        File file = new File(filename);
        writeFile(file, data);
    }

    public static void writeFile(File file, byte[] data) throws BackendException {
        try {
            FileUtils.writeByteArrayToFile(file, data);
        } catch (Exception exception) {
            throw new BackendException(exception);
        }
    }

    public static boolean exists(File file) {
        return file.exists();
    }

    public static boolean isFile(File file) {
        return file.isFile();
    }

    public static void deleteFile(LogService logService, String file) {
        deleteFile(logService, new File(file));
    }

    public static void deleteFile(LogService logService, File file) {
        logService.log(FileUtil.class, "Deleting file \"" + file + "\".");
        file.delete();
    }

    public static void renameFile(LogService logService, File oldFile, File newFile) throws BackendException {
        logService.log(FileUtil.class, "Renaming file \"" + oldFile + "\" to file \"" + newFile + "\".");
        try {
            FileUtils.moveFile(oldFile, newFile);
        } catch (IOException e) {
            throw new BackendException(e);
        }
    }

    public static void copyFile(LogService logService, File fromFile, File newFile) throws BackendException {
        logService.log(FileUtil.class, "Copying file \"" + fromFile + "\" to file \"" + newFile + "\".");
        try {
            FileUtils.copyFile(fromFile, newFile);
        } catch (IOException e) {
            throw new BackendException(e);
        }
    }

    public static long getSize(String file) throws BackendException {
        return getSize(new File(file));
    }

    public static long getSize(File file) throws BackendException {
        try {
            return Files.size(file.toPath());
        } catch (IOException exception) {
            throw new BackendException(exception);
        }
    }

    public static String createPath(String... folders) {
        return String.join(File.separator, folders) + File.separator;
    }

}
