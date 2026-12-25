package com.koinonia.privacy.model.gateways;

import com.koinonia.privacy.model.Policy;
import java.util.List;

public interface PolicyRepository {
    List<Policy> findPublished();
}
