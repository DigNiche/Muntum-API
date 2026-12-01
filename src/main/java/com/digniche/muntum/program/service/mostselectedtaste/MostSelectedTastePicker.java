package com.digniche.muntum.program.service.mostselectedtaste;

import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot.RankedKeyword;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * 키워드 순위 순서대로 돌며 그 키워드와 연결된 프로그램들 중 하나를 랜덤으로 고른다.
 */
@Component
public class MostSelectedTastePicker {

    public record Pick(
        UUID keywordId,
        String keywordName,
        UUID programId
    ) { }


    /**
     * 키워드 순위 목록을 받아 키워드마다 프로그램 id를 최대 하나씩 골라 목록으로 돌려준다.
     * @param ranked 순위 순서의 키워드. 각자 후보 프로그램 id 목록을 가진다.
     * @param size 돌려줄 카드의 최대 개수.
     * @param preferred 유지해야 하는 선택(키워드 id -> 프로그램 id). 순위상 제자리에 그대로 둔다.
     * @param deadIds 숨김/종료/삭제로 확인된 프로그램 id. 즉, 뽑으면 안 되는 프로그램 id
     * @return (키워드 id, 키워드 이름, 프로그램 id)의 목록. 순위 순서
     */
    public List<Pick> pick(List<RankedKeyword> ranked, int size, Map<UUID, UUID> preferred, Set<UUID> deadIds, RandomGenerator random) {
        // 새로 뽑을 수 없는 프로그램 id. preferred가 이미 쓰는 것을 합친다
        Set<UUID> used = new HashSet<>(deadIds);
        used.addAll(preferred.values());

        // 새로 뽑아야 하는 개수
        int newSlots = size - preferred.size();

        // 결과 목록
        List<Pick> picks = new ArrayList<>(); // size는 상한이 없으므로 용량을 미리 잡지 않는다
        for (RankedKeyword keyword : ranked) {
            // 결과가 다 찼는가
            if (picks.size() >= size) { break; }
            // 이 키워드가 preferred에 있는가
            UUID kept = preferred.get(keyword.id());
            if (kept != null) {
                picks.add(new Pick(keyword.id(), keyword.name(), kept));
                continue;
            }
            // 새로 뽑을 자리가 남았는가
            if (newSlots <= 0) {
                continue; // 뒷 순위에 preferred 키워드가 남아 있을 수 있으므로 continue
            }
            // 후보를 거른다: programIds에서 used에 있는 것을 뺀다
            List<UUID> candidates = keyword.programIds().stream().filter(id -> !used.contains(id)).toList();
            if (candidates.isEmpty()) {
                continue;
            }
            // 프로그램 하나 pick
            UUID selected = candidates.get(random.nextInt(candidates.size()));
            picks.add(new Pick(keyword.id(), keyword.name(), selected));
            used.add(selected);
            newSlots--;
        }
        return picks;
    }
}
