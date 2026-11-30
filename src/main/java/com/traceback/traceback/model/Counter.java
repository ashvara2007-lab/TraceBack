package com.traceback.traceback.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "counters")
public class Counter {

    @Id
    private String id;

    private long sequence;

    public Counter() {
    }

    public Counter(String id, long sequence) {
        this.id = id;
        this.sequence = sequence;
    }

    public String getId() {
        return id;
    }

    public long getSequence() {
        return sequence;
    }

    public void setId(String id) {
        this.id = id;
    }

    public void setSequence(long sequence) {
        this.sequence = sequence;
    }
}