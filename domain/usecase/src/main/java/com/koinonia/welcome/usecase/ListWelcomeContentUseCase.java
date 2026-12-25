package com.koinonia.welcome.usecase;

import com.koinonia.welcome.model.WelcomeContent;
import com.koinonia.welcome.model.gateways.WelcomeContentRepository;
import java.util.List;

public class ListWelcomeContentUseCase {
    private final WelcomeContentRepository contents;

    public ListWelcomeContentUseCase(WelcomeContentRepository contents) {
        this.contents = contents;
    }

    public List<WelcomeContent> list() {
        return contents.findApproved();
    }
}
