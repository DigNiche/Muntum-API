package com.digniche.muntum.program.service.mostselectedtaste;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** 생성자가 2개인 Provider를 Spring이 만들 수 있는지 확인한다 */
class MostSelectedTasteSnapshotProviderBeanTest {

    @Test
    void Spring이_Provider를_만들_수_있다() {
        new ApplicationContextRunner()
                .withBean(MostSelectedTasteSnapshotStore.class, () -> mock(MostSelectedTasteSnapshotStore.class))
                .withBean(MostSelectedTasteReader.class, () -> mock(MostSelectedTasteReader.class))
                .withUserConfiguration(MostSelectedTasteSnapshotProvider.class)
                .run(context -> assertThat(context)
                        .hasNotFailed()
                        .hasSingleBean(MostSelectedTasteSnapshotProvider.class));
    }
}
