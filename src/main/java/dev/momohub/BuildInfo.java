package dev.momohub;

import java.io.IOException;
import java.util.Properties;

public record BuildInfo(String version, String minecraft, String repository) {
    public static final BuildInfo CURRENT = load();

    private static BuildInfo load() {
        Properties props = new Properties();
        try (var stream = BuildInfo.class.getResourceAsStream("/momohub.properties")) {
            props.load(stream);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return new BuildInfo(props.getProperty("version"), props.getProperty("minecraft"), props.getProperty("repository"));
    }
}
