package com.digniche.muntum.program.service.mostselectedtaste;

/**
 * 정기 갱신 결과. 로그로 남김
 * - candidateCount는 키워드별 후보 수의 합(같은 프로그램이 여러 키워드에 있으면 그만큼 센다)
 */
public record MostSelectedTasteRefreshResult(
    int keywordCount,
    int candidateCount,
    int bytes // 저장한 JSON 크기
) { }
