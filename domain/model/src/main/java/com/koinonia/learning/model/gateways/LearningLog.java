package com.koinonia.learning.model.gateways;

import com.koinonia.learning.model.LearningEvent;

public interface LearningLog {
    void add(LearningEvent event);
}
