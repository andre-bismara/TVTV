package com.andrebismara.tvtv;

public class Channel {
    public final String name;
    public final String group;
    public final String url;

    public Channel(String name, String group, String url) {
        this.name = name;
        this.group = group;
        this.url = url;
    }

    @Override
    public String toString() {
        return name;
    }
}
