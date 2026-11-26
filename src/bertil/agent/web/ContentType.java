package bertil.agent.web;

public enum ContentType {

    TXT("text/plain"),
    JSON("application/json");

    private final String mime;

    ContentType(String mime) {
        this.mime = mime;
    }

    public String getMime() {
        return this.mime;
    }

}
