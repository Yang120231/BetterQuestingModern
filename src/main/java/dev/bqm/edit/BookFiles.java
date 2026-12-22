package dev.bqm.edit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

import com.google.gson.stream.JsonWriter;

import betterquesting.api.storage.BQ_Settings;
import betterquesting.api.utils.NBTConverter;
import betterquesting.core.BetterQuesting;
import betterquesting.storage.QuestSettings;

final class BookFiles {

    private final Path root;
    private final Path folder;

    BookFiles() throws IOException {
        root = BQ_Settings.curWorldDir.toPath();
        folder = Files.createDirectories(root.resolve("modern"));
    }

    NBTTagCompound load(String name) throws IOException {
        Path file = folder.resolve(name);
        try (java.io.InputStream input = Files.newInputStream(file)) {
            return CompressedStreamTools.readCompressed(input);
        }
    }

    NBTTagCompound visuals() throws IOException {
        return Files.exists(folder.resolve("visuals.dat")) ? load("visuals.dat") : new NBTTagCompound();
    }

    void store(String name, NBTTagCompound data) throws IOException {
        Path temp = Files.createTempFile(folder, "bqm", ".tmp");
        try {
            try (java.io.OutputStream out = Files.newOutputStream(temp)) {
                CompressedStreamTools.writeCompressed(data, out);
            }
            replace(temp, folder.resolve(name));
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // BQ's normal save handler logs IO failures internally. Stage the exact BQ format
    // here so a failed editor write can be reported and rolled back before broadcasting.
    void publish(BookData book, NBTTagCompound previous) throws IOException {
        NBTTagCompound config = book.serialize();
        config.removeTag("visuals");
        config.removeTag("schema");
        config.setTag("questSettings", QuestSettings.INSTANCE.writeToNBT(new NBTTagCompound()));
        config.setString("format", BetterQuesting.FORMAT);
        config.setString("build", BetterQuesting.VERSION);
        Path temp = Files.createTempFile(root, "modern", ".tmp");
        try {
            try (JsonWriter writer = new JsonWriter(Files.newBufferedWriter(temp, StandardCharsets.UTF_8))) {
                writer.setIndent("\t");
                NBTConverter.NBTtoJSON_Compound(config, writer, true);
            }
            store("visuals.dat", book.visuals);
            try {
                replace(temp, root.resolve("QuestDatabase.json"));
            } catch (IOException ex) {
                store("visuals.dat", previous);
                throw ex;
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private void replace(Path temp, Path destination) throws IOException {
        try {
            Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
