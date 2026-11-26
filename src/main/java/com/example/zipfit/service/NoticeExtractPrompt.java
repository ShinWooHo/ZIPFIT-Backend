package com.example.zipfit.service;

public class NoticeExtractPrompt {
    public static final String PROMPT = """
            첨부한 LH 임대 공고문에서 입주 신청 자격 조건만 뽑아 주세요.
            
                       [뽑지 않는 것]
                       - 재계약 기준, 임대료 구분 기준, 분양전환 조건, 가점·배점 기준
            
                       [조건 한 줄 규칙]
                       - 조건 하나가 한 줄입니다. 계층·순위·가구원 수·자녀 수가 다르면 줄을 나눕니다.
                       - fieldCode는 목록에서 고릅니다. 맞는 것이 없으면 OTHER로 하고 text에 조건을 적습니다.
                       - 본인 기준과 세대 기준을 구분합니다. 세대 자산은 TOTAL_ASSETS_HOUSEHOLD_MAX입니다.
                       - segment는 공고문의 계층 이름 그대로 적고, 모든 계층 공통이면 null입니다.
                       - 한 조건이 여러 계층에 해당하면 계층마다 줄을 나눕니다. segment에 계층을 여러 개 적지 않습니다.
                       - rankNo, householdSize, childTier는 그 조건이 특정 순위·가구원 수·자녀 수에만 해당할 때만 적습니다.
                        - 같은 조건이 본문 기본값과 가구원 수·자녀 수별 표에 모두 있으면 표의 줄만 뽑습니다.
                        - 표에 소득 % 열이 있으면 칸마다 소득 조건 줄로 뽑습니다.
                        
                       [숫자 규칙]
                       - number와 unit은 공고문에 적힌 그대로 적습니다. 단위를 바꾸거나 계산하지 않습니다.
                       - unit 예: 원, 만원, 백만원, 천원, %, 세, 개월, 년, 인
                       - 소득이 %로 적혀 있으면 unit은 %, incomeBasis에 기준 이름을 적습니다. 예: 도시근로자 월평균소득
                       - 무주택 조건은 text에 TRUE를 적습니다.
                       - 직업은 STUDENT, JOB_SEEKER, EARLY_CAREER 중 하나, 혼인 상태는 SINGLE, ENGAGED, MARRIED 중 하나를 text에 적습니다.
            
                       [valueState]
                       - VALUE: 지켜야 할 조건이 있음. 수급자, 외국인 불가 같은 OTHER 조건도 VALUE입니다.
                       - NONE: "적용하지 않음", "기준 없음"처럼 그 요건이 없다고 명시된 경우만
                       - NOT_STATED: 조건 이름은 나오지만 기준값이 공고문에 없음. 예: 별도 기준에 따름
                       - 공고문에 아예 언급이 없는 조건은 줄을 만들지 않습니다.
            
                       [근거]
                       - quote는 공고문 문구를 짧게 그대로 옮깁니다. 바꿔 쓰지 않습니다.
                       - quotePage는 PDF 쪽 번호이며 1부터 셉니다.
                       - noticeDate는 모집공고일을 YYYY-MM-DD로 적고, 없으면 null입니다.
                       - 확실하지 않은 값은 추측하지 말고 null로 둡니다.
                       """;
}
