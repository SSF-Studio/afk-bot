package io.github.santiagocst.afkbot;

public final class Profile {
    public static final int MAX_NAME_LENGTH = 24;

    private String name;
    private final ProfileSettings settings;

    public Profile(String name, ProfileSettings settings) {
        this.name = name;
        this.settings = settings;
    }

    public String name() {
        return name;
    }

    public void rename(String newName) {
        name = newName;
    }

    public ProfileSettings settings() {
        return settings;
    }
}
