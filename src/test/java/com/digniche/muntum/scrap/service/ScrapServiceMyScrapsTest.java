package com.digniche.muntum.scrap.service;

import com.digniche.muntum.keyword.repository.ProgramKeywordRepository;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.service.ProgramImageService;
import com.digniche.muntum.scrap.dto.request.ScrapSortType;
import com.digniche.muntum.scrap.repository.ScrapRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScrapServiceMyScrapsTest {

    @Mock private ScrapRepository scrapRepository;
    @Mock private ProgramImageService programImageService;
    @Mock private ProgramKeywordRepository programKeywordRepository;

    @InjectMocks private ScrapService scrapService;

    @Test
    void 내_스크랩_목록은_종료_상태를_뒤로_보낼_상태로_넘기고_고른_정렬을_그대로_쓴다() {
        UUID userId = UUID.randomUUID();
        when(scrapRepository.findMyScrapsWithProgram(any(), any(), any(), any())).thenReturn(Page.empty());

        scrapService.getMyScraps(userId, ScrapSortType.END_DATE, Sort.Direction.ASC, 1, 5);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(scrapRepository).findMyScrapsWithProgram(
                eq(userId),
                eq(List.of(ProgramStatus.ACTIVE, ProgramStatus.ENDED)),
                eq(ProgramStatus.ENDED),
                captor.capture());
        assertThat(captor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(captor.getValue().getPageSize()).isEqualTo(5);
        assertThat(captor.getValue().getSort().iterator().next())
                .isEqualTo(Sort.Order.asc("program.endDate"));
    }
}
