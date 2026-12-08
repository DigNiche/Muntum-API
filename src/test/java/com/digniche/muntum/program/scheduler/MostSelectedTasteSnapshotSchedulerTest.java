package com.digniche.muntum.program.scheduler;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.digniche.muntum.program.service.ProgramQueryService;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteRefreshResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MostSelectedTasteSnapshotSchedulerTest {

    @Mock private ProgramQueryService programQueryService;

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(MostSelectedTasteSnapshotScheduler.class);

    private MostSelectedTasteSnapshotScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new MostSelectedTasteSnapshotScheduler(programQueryService);
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logs);
    }

    @Test
    void 성공하면_개수와_크기를_INFO로_남긴다() {
        when(programQueryService.refreshMostSelectedTasteSnapshot())
                .thenReturn(new MostSelectedTasteRefreshResult(2, 3, 123));

        scheduler.refreshMostSelectedTasteSnapshot();

        assertThat(logs.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.INFO);
            assertThat(event.getFormattedMessage())
                    .startsWith("taste-cards snapshot refreshed keywords=2 candidates=3 bytes=123 elapsedMs=");
        });
    }

    @Test
    void 실패하면_예외를_밖으로_던지지_않고_스택과_함께_ERROR를_남긴다() {
        when(programQueryService.refreshMostSelectedTasteSnapshot()).thenThrow(new IllegalStateException("db"));

        assertThatCode(scheduler::refreshMostSelectedTasteSnapshot).doesNotThrowAnyException();

        assertThat(logs.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.ERROR);
            assertThat(event.getFormattedMessage()).startsWith("taste-cards snapshot refresh failed elapsedMs=");
            assertThat(event.getThrowableProxy()).isNotNull();
        });
    }

    @Test
    void 한국_시간_0시_8시_16시에_실행하고_트랜잭션을_열지_않는다() throws Exception {
        Method method = MostSelectedTasteSnapshotScheduler.class.getMethod("refreshMostSelectedTasteSnapshot");

        Scheduled scheduled = method.getAnnotation(Scheduled.class);
        assertThat(scheduled.cron()).isEqualTo("0 0 0,8,16 * * *");
        assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");
        assertThat(method.getAnnotation(Transactional.class)).isNull();
        assertThat(MostSelectedTasteSnapshotScheduler.class.getAnnotation(Transactional.class)).isNull();
    }
}
