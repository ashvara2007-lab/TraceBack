package com.traceback.traceback.repository;

import com.traceback.traceback.model.Counter;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CounterRepository extends MongoRepository<Counter, String> {
}