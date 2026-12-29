package com.koinonia.welcome.usecase;

import com.koinonia.welcome.WelcomeTexts;
import com.koinonia.welcome.model.WelcomeContent;
import com.koinonia.welcome.model.gateways.WelcomeContentRepository;
import java.util.List;

public class ListWelcomeContentUseCase implements WelcomeTexts {
    private final WelcomeContentRepository contents;

    public ListWelcomeContentUseCase(WelcomeContentRepository contents) {
        this.contents = contents;
    }

    public List<WelcomeContent> list() {
        return contents.findApproved();
    }

    @Override
    public List<Text> approved() {
        return list().stream().map(each -> new Text(each.title(), each.summary() + "\n" + each.body())).toList();
    }
}
