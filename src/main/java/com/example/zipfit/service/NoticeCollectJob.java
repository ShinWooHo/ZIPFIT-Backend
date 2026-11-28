package com.example.zipfit.service;

import org.springframework.data.domain.PageRequest;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.service.NoticeCollectService;
import com.example.zipfit.repository.NoticeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** 수집 작업 묶음. 서비스 바깥에서 불러야 @Transactional이 공고마다 따로 걸림 */
@Component
@RequiredArgsConstructor
public class NoticeCollectJob {

    private final NoticeRepository noticeRepository;
    private final NoticeCollectService noticeCollectService;

    // DB의 모든 공고에 상세 수집을 돌림 (하나 실패해도 나머지는 계속)
    public void collectAllDetails() {
        List<Notice> notices = noticeRepository.findAll();
        int ok = 0;     // 성공한 공고 수
        int fail = 0;   // 실패한 공고 수
        for (Notice n : notices) {
            // 접수일이 이미 채워진 공고는 상세를 다시 부르지 않음 (API 호출 아끼기)
            if (n.getApplyStartDate() != null) continue;
            try {
                noticeCollectService.collectDetail(n.getId());   // 공고 하나 = 트랜잭션 하나
                ok++;
            } catch (Exception e) {
                fail++;
                // 에러 메시지엔 요청 주소(키 포함)가 섞일 수 있어서 에러 종류 이름만 찍음
                System.out.println("===== 상세 실패: 공고 " + n.getId() + ", " + e.getClass().getSimpleName() + " =====");
            }
        }
        System.out.println("===== 상세 전체: 성공 " + ok + ", 실패 " + fail + " / 총 " + notices.size() + " =====");
    }

    // DB의 모든 공고에 공급정보 수집을 돌림 (하나 실패해도 나머지는 계속)
    public void collectAllSupplies(){
        List<Notice> notices = noticeRepository.findAll();
        int ok = 0;
        int fail = 0;
        for(Notice n : notices){
            try {
                //공고 하나 = 트랜잭션 하나
                noticeCollectService.collectSupply(n.getId());
                ok++;
            }catch (Exception e){
                fail++;// 키 섞이면 골아파지니까 에러 종류만 찍기
                System.out.println("===== 공급 실패 : 공고" + n.getId()
                        + ", " + e.getClass().getSimpleName() + "=====");
            }
        }
        System.out.println("===== 공급 전체: 성공 " + ok + "실패 " + fail + "/ 총 " + notices.size() + " =====");
    }

    // 접수마감이 아닌 대상 유형 공고 중 상세(첨부파일 목록)를 아직 못 받은 공고만, 새 공고부터 limit건
    public int collectOpenTargetDetails(int limit) {
        int ok = 0;
        for (Long id : noticeRepository.findOpenTargetIdsWithoutFiles(
                NoticeExtractRunner.TARGET_AIS_TYPES, PageRequest.of(0, limit))) {
            try {
                noticeCollectService.collectDetail(id);   // 공고 하나 = 트랜잭션 하나
                ok++;
            } catch (Exception e) {   // 에러 메시지엔 요청 주소(키 포함)가 섞일 수 있어서 에러 종류 이름만 찍음
                System.out.println("===== 상세 실패: 공고 " + id + ", " + e.getClass().getSimpleName() + " =====");
            }
        }
        return ok;
    }

    // 접수마감이 아닌 대상 유형 공고 중 공급정보를 아직 못 받은 공고만, 새 공고부터 limit건
    public int collectOpenTargetSupplies(int limit) {
        int ok = 0;
        for (Long id : noticeRepository.findOpenTargetIdsWithoutSupplies(
                NoticeExtractRunner.TARGET_AIS_TYPES, PageRequest.of(0, limit))) {
            try {
                noticeCollectService.collectSupply(id);
                ok++;
            } catch (Exception e) {
                System.out.println("===== 공급 실패: 공고 " + id + ", " + e.getClass().getSimpleName() + " =====");
            }
        }
        return ok;
    }
}
