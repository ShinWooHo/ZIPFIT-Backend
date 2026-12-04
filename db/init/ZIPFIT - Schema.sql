-- 집핏(ZIPFIT) 데이터베이스 (영문 이름 + 한글 COMMENT)
-- 실행 흐름
-- 신규 DB: 테이블 생성 → 외래 키 연결 → 조회 인덱스 생성 → 프로필 입력 항목 등록.
-- 기존 DB: 사용할 DB를 선택한 뒤 아래 '기존 DB 갱신 시작'부터 파일 끝까지 실행한다.
-- DB 초기화 SQL은 테이블 구조와 기본 입력 정의를 준비한다. 사용자 요청의 조회·저장은 애플리케이션에서 처리한다.
--
-- 기능별 데이터 흐름
-- 회원가입: 계정 정보와 혼인 정보를 users에 저장한다.
-- 인증: 로그인 시 refresh_token에 토큰 해시를 기록하고 재발급 시 기존 토큰을 교체한다.
-- 프로필 항목 조회: GET /input-fields → InputFieldService → input_field의 기본 항목 조회 및 검증 → 화면 구성용 응답.
-- 프로필 저장 구조: 회원 공통 답변은 user_profile, 특정 공고의 추가 답변은 user_answer에 연결한다.
-- 공고 판정 구조: notice 및 첨부파일 → extraction_run 및 eligibility_rule → review_log에 검수 이력 기록.
-- 판정에 쓸 데이터는 rule_field를 통해 사용자 입력 항목과 연결하고, 필요한 경우 income_standard를 참조한다.
-- 알림 구조: 회원 설정과 관심 조건을 보관하고 발송 결과를 notification_log에 기록할 수 있다.
-- 대화 구조: chat_session으로 회원 및 대상 공고를 구분하고 chat_message에 대화 내용을 보관한다.
--
-- 테이블 정의

-- 관리자 검수 이력. 공고에 대한 수정 전후 값과 검수 결과를 추적한다.
-- 조건 삭제 후에도 이력을 보관할 수 있도록 조건 참조는 외래 키에서 NULL로 처리한다.
CREATE TABLE review_log
(
    review_id     BIGINT NOT NULL AUTO_INCREMENT   COMMENT '검수 번호',
    notice_id     BIGINT NOT NULL COMMENT '공고 번호',
    rule_id       BIGINT NULL   COMMENT '수정한 조건 번호',
    admin_id      BIGINT NULL   COMMENT '검수 관리자',
    before_value  TEXT NULL   COMMENT '수정 전 값',
    after_value   TEXT NULL   COMMENT '수정 후 값',
    result_status VARCHAR(30) NULL   COMMENT '검수 결과',
    reviewed_at   DATETIME NULL   COMMENT '검수 일시',
    PRIMARY KEY (review_id)
) COMMENT='관리자 검수 이력';

-- 공고 조건 코드와 사용자 입력 코드를 연결한다.
-- input_code가 연결된 조건은 해당 입력 정의를 찾아 사용자 응답과 비교하는 데 사용할 수 있다.
CREATE TABLE rule_field
(
    field_code VARCHAR(40) NOT NULL COMMENT '조건 코드',
    label      VARCHAR(50) NULL   COMMENT '화면 표시 이름',
    input_code VARCHAR(40) NULL   COMMENT '비교할 입력 코드',
    PRIMARY KEY (field_code)
) COMMENT='조건 항목';

-- 회원별 관심 지역 또는 공급 유형을 각각 저장한다. 광역 지역과 시 단위 선택값도 문자열로 저장한다.
-- ALL은 전체 범위를 나타내며, 관심 조건이 없는 경우에도 전체 공고를 대상으로 한다.
CREATE TABLE notification_interest
(
    interest_id BIGINT      NOT NULL AUTO_INCREMENT   COMMENT '관심 번호',
    user_id     BIGINT      NOT NULL COMMENT '회원 번호',
    region      VARCHAR(50) NULL COMMENT '관심 지역',
    supply_type VARCHAR(40) NULL COMMENT '관심 공급 유형',
    PRIMARY KEY (interest_id),
    UNIQUE KEY uk_notification_interest (user_id, region, supply_type)
) COMMENT='알림 관심 조건';

-- 공고에 속한 단지와 주택형별 공급 내역. 공고 하나에 여러 공급 내역을 연결할 수 있다.
CREATE TABLE supply_unit
(
    supply_id    BIGINT NOT NULL AUTO_INCREMENT   COMMENT '공급 번호',
    notice_id    BIGINT NULL   COMMENT '공고 번호',
    house_type   VARCHAR(200) NULL   COMMENT '주택형',
    supply_count INT NULL   COMMENT '공급 호수',
    location     VARCHAR(200) NULL   COMMENT '소재지',
    sbd_lgo_nm   VARCHAR(100) NULL   COMMENT '단지명',
    PRIMARY KEY (supply_id)
) COMMENT='공급정보';

-- 공고 원문에서 자격 조건을 추출하는 실행 단위의 기록.
-- 추출 단계, 검증 결과, 모델과 토큰 수를 기록해 조건이 만들어진 경로를 추적할 수 있다.
CREATE TABLE extraction_run
(
    run_id        BIGINT NOT NULL AUTO_INCREMENT   COMMENT '실행 번호',
    notice_id     BIGINT NULL   COMMENT '공고 번호',
    model         VARCHAR(30) NULL   COMMENT '사용 모델',
    stage         VARCHAR(10) NULL   COMMENT '추출 단계',
    result        VARCHAR(10) NULL   COMMENT '검증 결과',
    input_tokens  INT NULL   COMMENT '입력 토큰 수',
    output_tokens INT NULL   COMMENT '출력 토큰 수',
    failure_reason TEXT NULL COMMENT '추출 또는 검증 실패 사유',
    created_at    DATETIME NULL   COMMENT '실행 일시',
    PRIMARY KEY (run_id)
) COMMENT='추출 실행 기록';

-- 회원 단위 대화의 시작점. 공고에 관한 대화는 notice_id로 해당 공고를 연결할 수 있다.
CREATE TABLE chat_session
(
    session_id        BIGINT      NOT NULL AUTO_INCREMENT   COMMENT '대화 번호',
    user_id           BIGINT      NOT NULL COMMENT '회원 번호',
    conversation_type VARCHAR(20) NOT NULL DEFAULT 'NOTICE' COMMENT '대화 종류(공고/입력 도움)',
    notice_id         BIGINT NULL   COMMENT '공고 번호(공고 대화일 때)',
    created_at        DATETIME NULL   COMMENT '대화 시작 일시',
    PRIMARY KEY (session_id)
) COMMENT='챗봇 대화';

-- 회원별 알림 수신 여부, 채널, 주소 및 동의 정보.
-- 회원 번호가 기본 키이므로 회원당 한 행을 보관한다.
CREATE TABLE notification_setting
(
    user_id       BIGINT NOT NULL COMMENT '회원 번호',
    new_notice_yn BOOLEAN NULL   COMMENT '새 공고 알림 여부',
    recommend_yn  BOOLEAN NULL   COMMENT '추천 알림 여부',
    channel       VARCHAR(10) NULL   COMMENT '수신 채널',
    contact       VARCHAR(100) NULL   COMMENT '수신 주소',
    consent_at    DATETIME NULL   COMMENT '알림 동의 시각',
    PRIMARY KEY (user_id)
) COMMENT='알림 설정';

-- 한 대화에 속한 개별 메시지. session_id로 대화와 연결하며 발신 역할과 작성 시각을 보관한다.
CREATE TABLE chat_message
(
    message_id    BIGINT NOT NULL AUTO_INCREMENT   COMMENT '메시지 번호',
    session_id    BIGINT NOT NULL COMMENT '대화 번호',
    role          VARCHAR(10) NULL   COMMENT '보낸 쪽',
    content       TEXT NULL   COMMENT '메시지 내용',
    model         VARCHAR(30) NULL   COMMENT '답변 모델',
    input_tokens  INT NULL   COMMENT '입력 토큰 수',
    output_tokens INT NULL   COMMENT '출력 토큰 수',
    created_at    DATETIME NULL   COMMENT '보낸 일시',
    PRIMARY KEY (message_id)
) COMMENT='챗봇 메시지';

-- 회원에게 공통으로 적용되는 프로필 답변. 회원 번호가 기본 키이므로 회원당 한 행을 보관한다.
-- 학업·직업은 코드 목록으로 관리한다. 무주택의 UNKNOWN은 사용자가 선택한 모름이며 NULL은 미입력이다.
-- 월소득, 자산, 차량 가액은 원 단위로 입력받으며, DB의 문자열 컬럼은 암호화 값 보관을 위한 정의다.
CREATE TABLE user_profile
(
    user_id                BIGINT NOT NULL COMMENT '회원 번호',
    birth_date             DATE NULL   COMMENT '생년월일',
    occupation_groups      JSON NULL   COMMENT '학업·직업 계층(복수 선택 목록)',
    homeless_self_yn       VARCHAR(7) NULL   COMMENT '본인 무주택 응답 코드(TRUE/FALSE/UNKNOWN)',
    homeless_household_yn  VARCHAR(7) NULL   COMMENT '본인을 포함한 가구의 무주택 응답 코드(TRUE/FALSE/UNKNOWN)',
    household_size         TINYINT NULL   COMMENT '가구원 수',
    monthly_income         VARCHAR(255) NULL   COMMENT '본인 월소득(암호화)',
    total_assets_self      VARCHAR(255) NULL   COMMENT '총자산 본인 명의(암호화)',
    total_assets_household VARCHAR(255) NULL   COMMENT '총자산 세대 합산(암호화)',
    car_value_self         VARCHAR(255) NULL   COMMENT '자동차 가액 본인 명의(암호화)',
    car_value_household    VARCHAR(255) NULL   COMMENT '자동차 가액 세대 합산(암호화)',
    updated_at             DATETIME NULL   COMMENT '수정 일시',
    PRIMARY KEY (user_id)
) COMMENT='회원 기본 정보';

-- 회원에게 어떤 공고 알림을 보냈는지와 발송 결과를 기록한다.
-- 회원, 공고, 알림 유형이 모두 지정된 경우 같은 조합을 중복 기록할 수 없다.
CREATE TABLE notification_log
(
    noti_id   BIGINT NOT NULL AUTO_INCREMENT   COMMENT '알림 번호',
    user_id   BIGINT NULL   COMMENT '수신 회원',
    notice_id BIGINT NULL   COMMENT '알린 공고',
    noti_type VARCHAR(20) NULL   COMMENT '알림 종류',
    status    VARCHAR(20) NULL   COMMENT '발송 결과',
    sent_at   DATETIME NULL   COMMENT '발송 일시',
    PRIMARY KEY (noti_id),
    UNIQUE KEY uk_notification_log_once (user_id, notice_id, noti_type)
) COMMENT='알림 발송 이력';

-- 외부 공고의 공통 정보. 내·외부 식별자는 notice_id와 pan_id로 관리한다.
-- 게시·마감·접수 일시를 구분하고, 정정공고는 원 공고 번호를 함께 보관할 수 있다.
CREATE TABLE notice
(
    notice_id          BIGINT NOT NULL AUTO_INCREMENT   COMMENT '공고 번호',
    source             VARCHAR(10) NULL   COMMENT '출처 기관',
    pan_id             VARCHAR(30) NULL   COMMENT '공고 식별번호',
    upp_ais_tp_cd      VARCHAR(5) NULL   COMMENT '공고 유형 코드',
    ais_tp_cd          VARCHAR(5) NULL   COMMENT '세부 유형 코드',
    spl_inf_tp_cd      VARCHAR(5) NULL   COMMENT '공급정보 구분 코드',
    ccr_cnnt_sys_ds_cd VARCHAR(5) NULL   COMMENT '연계시스템 구분 코드',
    supply_type        VARCHAR(40) NULL   COMMENT '공급 유형',
    title              VARCHAR(300) NULL   COMMENT '공고명',
    region             VARCHAR(50) NULL   COMMENT '지역',
    notice_date        DATETIME NULL   COMMENT '모집공고일',
    post_date          DATETIME NULL   COMMENT '게시일',
    close_date         DATETIME NULL   COMMENT '공고 마감일',
    apply_start_date   DATETIME NULL   COMMENT '접수 시작일',
    apply_end_date     DATETIME NULL   COMMENT '접수 마감일',
    sh_details_draft   LONGTEXT NULL   COMMENT 'SH 접수 일정·공급정보 추출 초안과 원문 근거',
    apply_deadline     DATETIME NULL   COMMENT '인터넷 접수 마감 일시(공고문에서 읽음). NULL이면 시각을 모르므로 접수 마감일 그날 끝까지로 본다',
    apply_method       VARCHAR(50) NULL   COMMENT '신청 방식',
    status             VARCHAR(20) NULL   COMMENT '공고 상태',
    is_correction      BOOLEAN NULL   COMMENT '정정공고 여부',
    original_notice_id BIGINT NULL   COMMENT '원 공고 번호(정정공고일 때)',
    detail_url         VARCHAR(500) NULL   COMMENT '상세 주소',
    first_seen_at      DATETIME NULL   COMMENT '최초 수집 일시',
    extract_status     VARCHAR(30) NULL   COMMENT '추출 상태',
    updated_at         DATETIME NULL   COMMENT '수정 일시',
    PRIMARY KEY (notice_id),
    UNIQUE KEY uk_notice_external_id (pan_id)
) COMMENT='공고';

-- 공고문·첨부자료의 파일명, 제공 주소, 서버 보관 경로와 삭제 예정일을 보관한다.
CREATE TABLE notice_file
(
    file_id       BIGINT NOT NULL AUTO_INCREMENT   COMMENT '파일 번호',
    notice_id     BIGINT NULL   COMMENT '공고 번호',
    file_role     VARCHAR(30) NULL   COMMENT '파일 종류',
    file_name     VARCHAR(300) NULL   COMMENT '파일명',
    file_url      VARCHAR(500) NULL   COMMENT '파일 주소',
    server_path   VARCHAR(500) NULL   COMMENT '서버 보관 경로(검수용 원본)',
    -- SH PDF 중복 등록 방지용 해시. 기존 첨부와 LH 첨부는 NULL로 둔다.
    sh_pdf_sha256 CHAR(64) NULL   COMMENT 'SH PDF 원본의 SHA-256 해시',
    delete_after  DATE NULL   COMMENT '삭제 예정일(마감 후 1년)',
    PRIMARY KEY (file_id),
    -- 같은 PDF가 동시에 들어와도 해시가 있는 SH 업로드는 한 건만 저장한다.
    UNIQUE KEY uk_notice_file_sh_pdf_sha256 (sh_pdf_sha256)
) COMMENT='공고 첨부파일';

-- 공고별 추가 질문에 대한 회원의 답변. 회원, 입력 항목, 관련 공고를 연결한다.
-- 질문의 이름과 선택지는 input_field에서 찾고, 실제 응답은 answer_value에 보관한다.
CREATE TABLE user_answer
(
    answer_id    BIGINT      NOT NULL AUTO_INCREMENT   COMMENT '답변 번호',
    user_id      BIGINT      NOT NULL COMMENT '회원 번호',
    input_code   VARCHAR(40) NOT NULL COMMENT '입력 코드',
    notice_id    BIGINT NULL   COMMENT '답한 공고 번호',
    answer_value VARCHAR(255) NULL   COMMENT '답한 값(장애·임신 암호화)',
    answered_at  DATETIME NULL   COMMENT '답한 날짜',
    consent_at   DATETIME NULL   COMMENT '저장 동의 일자',
    PRIMARY KEY (answer_id)
) COMMENT='공고별 추가 답변';

-- 기준 연도, 기준 종류, 가구원 수별 월소득 100% 기준값을 보관한다.
-- 공고가 소득 기준의 비율을 제시할 때 해당 조건을 계산하는 데 사용할 수 있다.
CREATE TABLE income_standard
(
    std_id         BIGINT NOT NULL AUTO_INCREMENT   COMMENT '기준 번호',
    std_year       SMALLINT NULL   COMMENT '기준 연도',
    basis          VARCHAR(20) NULL   COMMENT '소득 기준 종류',
    household_size TINYINT NULL   COMMENT '가구원 수',
    amount_100pct  BIGINT NULL   COMMENT '100% 기준 월소득',
    PRIMARY KEY (std_id),
    UNIQUE KEY uk_income_standard (std_year, basis, household_size)
) COMMENT='소득 기준표';

-- 공고와 대상 계층별 자격 조건. 조건 코드, 수치·문장 값, 가산 조건 등을 보관한다.
-- 추출 실행과 원문 인용·쪽수를 함께 기록해 관리자 검수에서 출처를 확인할 수 있다.
CREATE TABLE eligibility_rule
(
    rule_id        BIGINT NOT NULL AUTO_INCREMENT   COMMENT '조건 번호',
    notice_id      BIGINT NULL   COMMENT '공고 번호',
    run_id         BIGINT NULL   COMMENT '추출 실행 번호',
    segment        VARCHAR(50) NULL   COMMENT '대상 계층',
    rank_no        TINYINT NULL   COMMENT '순위',
    field_code     VARCHAR(40) NULL   COMMENT '조건 코드',
    household_size TINYINT NULL   COMMENT '가구원 수',
    value_state    VARCHAR(20) NULL   COMMENT '값 상태',
    value_num      DECIMAL(15, 2) NULL   COMMENT '숫자 값(금액은 원 단위)',
    value_text     VARCHAR(200) NULL   COMMENT '문장 값',
    income_basis   VARCHAR(50) NULL   COMMENT '소득 기준 종류',
    addon_kind     VARCHAR(20) NULL   COMMENT '가산 구분',
    child_tier     TINYINT NULL   COMMENT '자녀 수 구간',
    quote          TEXT NULL   COMMENT '원문 근거',
    quote_page     SMALLINT NULL   COMMENT '근거 쪽수',
    verified_yn    BOOLEAN NULL   COMMENT '검증 통과 여부',
    PRIMARY KEY (rule_id)
) COMMENT='공고별 자격 조건';

-- 공고문에 적힌 입주자 선정 순위 기준. 신청 자격(eligibility_rule)과 따로 둔다.
-- 순위는 신청을 막는 조건이 아니라 당첨 우선순위라서, 자격 판정에 섞으면 순위 밖인 사람이 신청 불가로 나온다.
-- 단지와 전용면적 범위마다 기준이 달라 줄을 나눈다. 순위 없이 뽑는 공고는 rank_no가 NULL인 표시 줄 하나만 둔다.
CREATE TABLE notice_rank_rule
(
    rank_rule_id BIGINT NOT NULL AUTO_INCREMENT   COMMENT '순위 기준 번호',
    notice_id    BIGINT NOT NULL   COMMENT '공고 번호',
    complex_name VARCHAR(100) NULL   COMMENT '단지명(supply_unit.sbd_lgo_nm과 같은 글자). NULL이면 공고의 모든 단지',
    segment      VARCHAR(50) NULL   COMMENT '계층·공급 대상 이름(청년, 신혼부부 등). NULL이면 모든 신청자',
    area_from    DECIMAL(6, 2) NULL   COMMENT '전용면적 하한(㎡, 이상). NULL이면 하한 없음',
    area_below   DECIMAL(6, 2) NULL   COMMENT '전용면적 상한(㎡, 미만). NULL이면 상한 없음',
    rank_no      TINYINT NULL   COMMENT '순위. 표시 줄(선착순 등)은 NULL',
    kind         VARCHAR(20) NOT NULL   COMMENT '기준 종류: RESIDENCE(거주 지역), PLACE(거주지 또는 대학·직장 소재지), SUBSCRIPTION(청약 납입 횟수), REST(앞 순위가 아닌 사람 전부), OTHER(문장 기준), FIRST_COME·NOT_STATED·REVIEW(표시 줄), PRIOR(표시 줄: 먼저 적용되는 다른 순위 체계 안내)',
    regions      VARCHAR(500) NULL   COMMENT '거주 지역 목록(쉼표 구분, 시·도부터)',
    min_count    INT NULL   COMMENT '청약통장 최소 납입 횟수',
    rule_text    VARCHAR(300) NULL   COMMENT '기준을 풀어 쓴 문장',
    quote        TEXT NULL   COMMENT '원문 근거',
    quote_page   SMALLINT NULL   COMMENT '근거 쪽수',
    model        VARCHAR(50) NULL   COMMENT '추출한 모델',
    created_at   DATETIME NULL   COMMENT '추출 시각',
    PRIMARY KEY (rank_rule_id),
    KEY idx_notice_rank_rule_notice (notice_id)
) COMMENT='공고별 선정 순위 기준';

-- 가입 시 받는 계정과 혼인 정보의 기준 테이블.
-- 이메일 고유 키로 계정 중복을 막고 로그인 검증에 사용하는 비밀번호 해시를 보관한다.
-- 챗봇 이용 동의는 가입 때 받지 않고, 챗봇을 처음 쓸 때 받아 chat_consent_at에 기록한다(NULL이면 미동의).
CREATE TABLE users
(
    user_id            BIGINT      NOT NULL AUTO_INCREMENT   COMMENT '회원 번호',
    email              VARCHAR(100) NULL   COMMENT '이메일',
    password_hash      VARCHAR(255) NULL   COMMENT '비밀번호(암호화)',
    name               VARCHAR(50) NULL   COMMENT '이름',
    marital_status     VARCHAR(20) NOT NULL COMMENT '혼인 여부(미혼/예비신혼/기혼)',
    marriage_date      DATE NULL   COMMENT '혼인일(기혼일 때만)',
    role               VARCHAR(10) NOT NULL DEFAULT 'USER' COMMENT '회원 구분(사용자, 관리자)',
    privacy_consent_at DATETIME NULL   COMMENT '개인정보 동의 시각',
    chat_consent_at    DATETIME NULL   COMMENT '챗봇 이용 동의 시각(NULL이면 미동의)',
    created_at         DATETIME NULL   COMMENT '가입 일시',
    PRIMARY KEY (user_id),
    UNIQUE KEY uk_users_email (email)
) COMMENT='회원';

-- 로그인 세션의 갱신에 사용하는 토큰 해시와 만료 시각을 보관한다.
-- 인증 서비스가 재발급·로그아웃을 처리할 때 회원과 토큰을 식별하는 데 사용한다.
CREATE TABLE refresh_token
(
    token_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '토큰 번호',
    user_id    BIGINT   NOT NULL COMMENT '회원 번호',
    token_hash CHAR(64) NOT NULL COMMENT '리프레시 토큰 해시(SHA-256)',
    expires_at DATETIME NOT NULL COMMENT '만료 일시',
    created_at DATETIME NOT NULL COMMENT '발급 일시',
    PRIMARY KEY (token_id),
    UNIQUE KEY uk_refresh_token_hash (token_hash)
) COMMENT='리프레시 토큰';

-- 화면에 보낼 질문의 정의. input_code로 입력 형식, 선택지, 단위를 찾는다.
-- 기본 항목 조회에서는 is_basic이 TRUE인 항목을 사용한다. 선택지에는 코드와 표시 문구를 담는다.
CREATE TABLE input_field
(
    input_code        VARCHAR(40) NOT NULL COMMENT '입력 코드',
    label             VARCHAR(50) NULL   COMMENT '화면 표시 이름',
    input_type        VARCHAR(10) NULL   COMMENT '입력 형식: 숫자/날짜/선택/예·아니오',
    is_basic          BOOLEAN NULL   COMMENT '기본 항목 여부',
    check_method      TEXT NULL   COMMENT '확인 방법',
    check_url         VARCHAR(500) NULL   COMMENT '확인 사이트 주소',
    check_source      VARCHAR(200) NULL   COMMENT '확인 방법 출처',
    checked_on        DATE NULL   COMMENT '확인 일자',
    question_template VARCHAR(300) NULL   COMMENT '질문 문구 틀',
    choice_options    VARCHAR(500) NULL   COMMENT '버튼 선택지',
    unit              VARCHAR(20) NULL   COMMENT '단위',
    PRIMARY KEY (input_code)
) COMMENT='입력 항목';

-- 외래 키 설정
-- 모든 테이블을 생성한 뒤 참조 관계를 연결한다.
-- 회원 삭제 시 프로필, 토큰, 알림 설정 등 해당 회원에 종속된 행은 CASCADE로 정리된다.
ALTER TABLE notification_setting
    ADD CONSTRAINT fk_notification_setting_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE user_profile
    ADD CONSTRAINT fk_user_profile_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE notification_interest
    ADD CONSTRAINT fk_notification_interest_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE user_answer
    ADD CONSTRAINT fk_user_answer_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE user_answer
    ADD CONSTRAINT fk_user_answer_input_field FOREIGN KEY (input_code) REFERENCES input_field (input_code);
ALTER TABLE user_answer
    ADD CONSTRAINT fk_user_answer_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id) ON DELETE CASCADE;
-- 공고의 첨부파일·공급정보·조건은 공고를, 추출된 조건은 추출 실행을 참조한다.
-- 조건 코드는 rule_field를, rule_field의 입력 코드는 input_field를 참조한다.
ALTER TABLE notice_file
    ADD CONSTRAINT fk_notice_file_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE supply_unit
    ADD CONSTRAINT fk_supply_unit_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE extraction_run
    ADD CONSTRAINT fk_extraction_run_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE eligibility_rule
    ADD CONSTRAINT fk_eligibility_rule_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE eligibility_rule
    ADD CONSTRAINT fk_eligibility_rule_extraction_run FOREIGN KEY (run_id) REFERENCES extraction_run (run_id);
ALTER TABLE eligibility_rule
    ADD CONSTRAINT fk_eligibility_rule_rule_field FOREIGN KEY (field_code) REFERENCES rule_field (field_code);
ALTER TABLE rule_field
    ADD CONSTRAINT fk_rule_field_input_field FOREIGN KEY (input_code) REFERENCES input_field (input_code);
ALTER TABLE notice_rank_rule
    ADD CONSTRAINT fk_notice_rank_rule_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id) ON DELETE CASCADE;
-- 검수 이력은 공고를 참조한다. 조건이 삭제되면 조건 참조만 NULL로 바뀐다.
ALTER TABLE review_log
    ADD CONSTRAINT fk_review_log_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE review_log
    ADD CONSTRAINT fk_review_log_eligibility_rule FOREIGN KEY (rule_id) REFERENCES eligibility_rule (rule_id) ON DELETE SET NULL;
ALTER TABLE review_log
    ADD CONSTRAINT fk_review_log_users FOREIGN KEY (admin_id) REFERENCES users (user_id) ON DELETE SET NULL;
-- 알림 이력은 회원·공고에 연결된다. 대화는 회원에, 개별 메시지는 대화에 종속된다.
ALTER TABLE notification_log
    ADD CONSTRAINT fk_notification_log_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE notification_log
    ADD CONSTRAINT fk_notification_log_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE chat_session
    ADD CONSTRAINT fk_chat_session_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE chat_session
    ADD CONSTRAINT fk_chat_session_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE chat_message
    ADD CONSTRAINT fk_chat_message_chat_session FOREIGN KEY (session_id) REFERENCES chat_session (session_id) ON DELETE CASCADE;
ALTER TABLE refresh_token
    ADD CONSTRAINT fk_refresh_token_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;

-- 대표 조회 경로에 사용하는 인덱스
-- 공고별 자격 조건을 찾는 데 사용한다.
CREATE INDEX idx_rule_notice ON eligibility_rule (notice_id);
-- 공고 상태를 먼저 필터링하고 마감일 조건을 함께 조회하는 데 사용한다.
CREATE INDEX idx_notice_status_deadline ON notice (status, close_date);
-- 회원별로 특정 입력 코드에 대한 답변을 찾는 데 사용한다.
CREATE INDEX idx_answer_user_field ON user_answer (user_id, input_code);

-- 기존 DB 갱신 시작: 이미 생성된 DB에서는 이 줄부터 파일 끝까지 실행한다.

ALTER TABLE notification_interest
    MODIFY region VARCHAR(50) NULL,
    MODIFY supply_type VARCHAR(40) NULL;

-- 인터넷 접수 마감 일시. LH API는 접수 마감 날짜만 주므로 시각은 공고문에서 읽어 따로 둔다(신규 DB는 위에서 이미 만들어 건너뜀).
-- 마감 여부는 COALESCE(apply_deadline, DATE(apply_end_date) + INTERVAL 1 DAY) <= NOW() 로 본다.
-- apply_end_date는 시각이 00:00이라 NOW()와 바로 비교하면 마감일 아침에 이미 마감으로 나온다.
-- [주의] 서버를 띄우기 전에 실행한다. Notice 엔티티가 이 칸을 읽으므로 칸이 없는 DB에서는 공고 조회(목록·상세)가 전부 실패한다.
-- 공고 목록(#7)과 지역별 접수 중 수(#10)는 이 시각을 쓰지 않고 날짜만 본다: 접수마감이 아니고 apply_end_date가 오늘 0시 이후(또는 NULL)인 공고.
ALTER TABLE notice
    ADD COLUMN IF NOT EXISTS apply_deadline DATETIME NULL COMMENT '인터넷 접수 마감 일시(공고문에서 읽음). NULL이면 시각을 모르므로 접수 마감일 그날 끝까지로 본다' AFTER apply_end_date;

-- 공고별 선정 순위 기준 표. 기존 DB에는 없으므로 여기서 만든다(신규 DB는 위에서 이미 만들어 건너뜀).
-- quote_page(근거 쪽수)는 공고문 pdf 여러 개를 같이 읽은 공고에서는 NULL이다(어느 파일의 쪽인지 알 수 없음).
CREATE TABLE IF NOT EXISTS notice_rank_rule
(
    rank_rule_id BIGINT NOT NULL AUTO_INCREMENT   COMMENT '순위 기준 번호',
    notice_id    BIGINT NOT NULL   COMMENT '공고 번호',
    complex_name VARCHAR(100) NULL   COMMENT '단지명(supply_unit.sbd_lgo_nm과 같은 글자). NULL이면 공고의 모든 단지',
    segment      VARCHAR(50) NULL   COMMENT '계층·공급 대상 이름(청년, 신혼부부 등). NULL이면 모든 신청자',
    area_from    DECIMAL(6, 2) NULL   COMMENT '전용면적 하한(㎡, 이상). NULL이면 하한 없음',
    area_below   DECIMAL(6, 2) NULL   COMMENT '전용면적 상한(㎡, 미만). NULL이면 상한 없음',
    rank_no      TINYINT NULL   COMMENT '순위. 표시 줄(선착순 등)은 NULL',
    kind         VARCHAR(20) NOT NULL   COMMENT '기준 종류: RESIDENCE, PLACE, SUBSCRIPTION, REST, OTHER, FIRST_COME·NOT_STATED·REVIEW·PRIOR(표시 줄)',
    regions      VARCHAR(500) NULL   COMMENT '거주 지역 목록(쉼표 구분)',
    min_count    INT NULL   COMMENT '청약통장 최소 납입 횟수',
    rule_text    VARCHAR(300) NULL   COMMENT '기준 문장',
    quote        TEXT NULL   COMMENT '원문 근거',
    quote_page   SMALLINT NULL   COMMENT '근거 쪽수',
    model        VARCHAR(50) NULL   COMMENT '추출한 모델',
    created_at   DATETIME NULL   COMMENT '저장 시각',
    PRIMARY KEY (rank_rule_id),
    KEY idx_notice_rank_rule_notice (notice_id),
    CONSTRAINT fk_notice_rank_rule_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id) ON DELETE CASCADE
) COMMENT='공고별 선정 순위 기준';
-- 계층(청년, 신혼부부 등)마다 순위 기준이 다른 유형(행복주택 등)을 담으려고 더한 칸
ALTER TABLE notice_rank_rule
    ADD COLUMN IF NOT EXISTS segment VARCHAR(50) NULL COMMENT '계층·공급 대상 이름(청년, 신혼부부 등). NULL이면 모든 신청자' AFTER complex_name;

-- LH 공지사항의 신청(접수)현황 글과, 거기서 읽어 공고에 붙인 숫자. 신규 DB와 기존 DB 모두 여기서 만든다.
CREATE TABLE IF NOT EXISTS apply_status_post
(
    post_id       BIGINT NOT NULL AUTO_INCREMENT   COMMENT '신청현황 글 번호',
    bbs_sn        VARCHAR(20) NOT NULL   COMMENT 'LH 공지사항 글 번호(bbsSn)',
    sys_cd        VARCHAR(5) NOT NULL   COMMENT 'LH 시스템 구분(ccrCnntSysDsCd). 글 주소를 만들 때 씀',
    title         VARCHAR(300) NOT NULL   COMMENT '글 제목',
    housing_type  VARCHAR(40) NULL   COMMENT '목록의 유형 칸(국민임대 등)',
    posted_date   DATE NULL   COMMENT '게시일',
    file_name     VARCHAR(300) NULL   COMMENT '읽은 첨부 파일 이름',
    announce_date DATE NULL   COMMENT '파일·제목에서 읽은 모집공고일',
    stage         VARCHAR(20) NULL   COMMENT 'FINAL(접수 마감 뒤 최종), INTERIM(접수 도중), UNKNOWN',
    basis         VARCHAR(100) NULL   COMMENT '모집 인원 칸의 이름(모집할 예비자수 등)',
    result        VARCHAR(20) NOT NULL   COMMENT '처리 결과: SAVED, NO_MATCH, NO_DATA, NO_FILE, UNSUPPORTED, REVIEW',
    model         VARCHAR(50) NULL   COMMENT '추출한 모델',
    created_at    DATETIME NULL   COMMENT '처리 시각',
    PRIMARY KEY (post_id),
    UNIQUE KEY uk_apply_status_post_bbs (bbs_sn)
) COMMENT='LH 공지사항 신청현황 글';

CREATE TABLE IF NOT EXISTS notice_apply_status
(
    status_id       BIGINT NOT NULL AUTO_INCREMENT   COMMENT '신청현황 줄 번호',
    post_id         BIGINT NOT NULL   COMMENT '신청현황 글 번호',
    notice_id       BIGINT NOT NULL   COMMENT '공고 번호',
    complex_name    VARCHAR(100) NOT NULL   COMMENT '단지명(파일에 적힌 그대로)',
    house_type      VARCHAR(100) NOT NULL   COMMENT '주택형(파일에 적힌 그대로)',
    group_name      VARCHAR(100) NULL   COMMENT '공급 구분(1순위, 신혼부부 등)',
    recruit_count   INT NULL   COMMENT '모집 인원·호수. 파일에 없으면 NULL',
    applicant_count INT NOT NULL   COMMENT '신청자 수',
    PRIMARY KEY (status_id),
    KEY idx_notice_apply_status_notice (notice_id),
    CONSTRAINT fk_notice_apply_status_post FOREIGN KEY (post_id) REFERENCES apply_status_post (post_id) ON DELETE CASCADE,
    CONSTRAINT fk_notice_apply_status_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id) ON DELETE CASCADE
) COMMENT='공고별 신청현황 숫자';

-- ============================================================
-- ZIPFIT 프로필 입력 항목 등록 및 기존 DB 갱신
-- ============================================================
-- 테이블: user_profile, input_field
-- 사용 API: GET /input-fields
-- Controller: InputFieldController
-- Service: InputFieldService
--
-- 목적:
-- 무주택 답변을 저장할 컬럼을 정리하고 기본 입력 항목 8개를 등록하거나 갱신한다.
-- 새 DB를 초기화할 때는 앞에서 테이블을 생성한 뒤 이 구간이 실행된다.
--
-- 주의:
-- 1. input_code는 InputFieldService의 PROFILE_INPUT_CODES와 일치해야 한다.
-- 2. is_basic = TRUE인 항목만 기본 입력 항목으로 조회된다.
-- 3. choice_options는 JSON 배열 형식으로 저장한다.
-- 4. 선택지 value는 Java enum 이름과 일치해야 한다.
-- 5. 혼인 상태와 혼인일은 회원가입 화면에서 별도로 처리한다.
-- ============================================================
-- 챗봇 이용 동의 시각 컬럼을 추가한다. 이미 있으면 건너뛴다.
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS
    chat_consent_at DATETIME NULL COMMENT '챗봇 이용 동의 시각(NULL이면 미동의)'
    AFTER privacy_consent_at;

-- SH PDF 중복 방지용 해시 컬럼과 고유 인덱스를 추가한다. 이미 있으면 건너뛴다.
ALTER TABLE notice_file
    ADD COLUMN IF NOT EXISTS sh_pdf_sha256 CHAR (64) NULL COMMENT 'SH PDF 원본의 SHA-256 해시' AFTER server_path,
    ADD UNIQUE INDEX IF NOT EXISTS uk_notice_file_sh_pdf_sha256 (sh_pdf_sha256);

-- 기존 DB에 추출 실패 사유 컬럼을 추가한다. 이미 있으면 건너뛴다.
ALTER TABLE extraction_run
    ADD COLUMN IF NOT EXISTS failure_reason TEXT NULL COMMENT '추출 또는 검증 실패 사유';

-- 공고문 계층 이름과 소득 기준 이름이 20자를 넘는 경우가 있어 50자로 늘린다. 이미 50자면 그대로다.
ALTER TABLE eligibility_rule
    MODIFY segment VARCHAR(50) NULL COMMENT '대상 계층',
    MODIFY income_basis VARCHAR(50) NULL COMMENT '소득 기준 종류';

-- 소득 기준표(100% 월소득, 원). 공고문에서 뽑은 소득 규칙(기준 % + 가산)을 금액으로 계산할 때 쓴다.
-- 해마다 새 기준이 고시되면 같은 모양으로 8줄(1인~8인)을 추가한다. 코드는 고치지 않는다.
-- 한 연도는 1인~8인이 모두 있어야 쓰인다. 이미 있는 줄은 금액만 갱신한다.
-- basis: URBAN_WORKER = 도시근로자 가구원수별 가구당 월평균소득, MEDIAN = 기준 중위소득
INSERT INTO income_standard (std_year, basis, household_size, amount_100pct)
VALUES
    -- 2025년 도시근로자 월평균소득 (공고 3618·3649·3653의 금액표와 대조)
    (2025, 'URBAN_WORKER', 1, 3813363),
    (2025, 'URBAN_WORKER', 2, 5866270),
    (2025, 'URBAN_WORKER', 3, 8168429),
    (2025, 'URBAN_WORKER', 4, 8802202),
    (2025, 'URBAN_WORKER', 5, 9326985),
    (2025, 'URBAN_WORKER', 6, 9906263),
    (2025, 'URBAN_WORKER', 7, 10485541),
    (2025, 'URBAN_WORKER', 8, 11064819),
    -- 2026년 기준 중위소득 (보건복지부 고시 제2025-135호, 공고 3682의 금액표와 대조)
    (2026, 'MEDIAN', 1, 2564238),
    (2026, 'MEDIAN', 2, 4199292),
    (2026, 'MEDIAN', 3, 5359036),
    (2026, 'MEDIAN', 4, 6494738),
    (2026, 'MEDIAN', 5, 7556719),
    (2026, 'MEDIAN', 6, 8555952),
    (2026, 'MEDIAN', 7, 9515150),
    (2026, 'MEDIAN', 8, 10474348),
    -- 2027년 기준 중위소득 (2026.7.28. 중앙생활보장위원회 의결, 보건복지부 누리집 표에서 1~7인 확인. 공고문 표와는 아직 대조 못 함)
    -- 8인은 표에 없어 7인 + (7인 - 6인)으로 계산함. 2026년 표에서 이 계산이 공고문 금액과 같음을 확인
    (2027, 'MEDIAN', 1, 2736042),
    (2027, 'MEDIAN', 2, 4480645),
    (2027, 'MEDIAN', 3, 5718091),
    (2027, 'MEDIAN', 4, 6929885),
    (2027, 'MEDIAN', 5, 8063019),
    (2027, 'MEDIAN', 6, 9129201),
    (2027, 'MEDIAN', 7, 10152665),
    (2027, 'MEDIAN', 8, 11176129)
ON DUPLICATE KEY UPDATE amount_100pct = VALUES(amount_100pct);
-- 현재 DB의 컬럼 타입을 확인한다. 신규 DB와 이미 갱신된 DB는 두 컬럼이 VARCHAR(7)이다.
-- 이전 타입이 남은 DB에서만 ALTER TABLE을 실행한다. DO 0은 테이블을 변경하지 않는다.
SET
@zipfit_housing_schema_sql = IF(
    (SELECT COUNT(*)
       FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'user_profile'
        AND COLUMN_NAME IN ('homeless_self_yn', 'homeless_household_yn')
        AND COLUMN_TYPE = 'varchar(7)') = 2,
    'DO 0',
    'ALTER TABLE user_profile
        MODIFY COLUMN homeless_self_yn VARCHAR(7) NULL COMMENT ''본인 무주택 응답 코드(TRUE/FALSE/UNKNOWN)'',
        MODIFY COLUMN homeless_household_yn VARCHAR(7) NULL COMMENT ''본인을 포함한 가구의 무주택 응답 코드(TRUE/FALSE/UNKNOWN)'''
);
PREPARE zipfit_housing_schema_change FROM @zipfit_housing_schema_sql;
EXECUTE zipfit_housing_schema_change;
DEALLOCATE PREPARE zipfit_housing_schema_change;
SET
@zipfit_housing_schema_sql = NULL;

-- 타입 변경 후 문자열이 된 '1'과 '0'만 변환한다.
-- 이미 변환된 코드와 미입력 상태인 NULL은 그대로 유지한다.
UPDATE user_profile
SET homeless_self_yn      = CASE homeless_self_yn
                                WHEN '1' THEN 'TRUE'
                                WHEN '0' THEN 'FALSE'
                                ELSE homeless_self_yn
    END,
    homeless_household_yn = CASE homeless_household_yn
                                WHEN '1' THEN 'TRUE'
                                WHEN '0' THEN 'FALSE'
                                ELSE homeless_household_yn
        END
WHERE homeless_self_yn IN ('0', '1')
   OR homeless_household_yn IN ('0', '1');

-- 모든 입력 항목은 공통 정의를 공유한다. 사용자마다 다른 응답은 각 답변 테이블에 기록한다.
-- 기존 input_code를 다시 넣으면 마지막 ON DUPLICATE KEY UPDATE에서 표시 설정을 갱신한다.
INSERT INTO input_field
(input_code, -- 항목 식별 코드 (PK)
 label, -- 화면에 표시할 항목명
 input_type, -- DATE / NUMBER / SELECT / MULTI
 is_basic, -- 기본 입력 항목 여부
 question_template, -- 사용자에게 표시할 질문
 choice_options, -- 선택형 입력의 선택지 JSON
 unit -- 입력값의 단위
)
VALUES

-- ------------------------------------------------------------
-- 1. 생년월일
-- DATE: 날짜 입력
-- 선택지가 필요하지 않으므로 choice_options = NULL
-- ------------------------------------------------------------
('BIRTH_DATE',
 '생년월일',
 'DATE',
 TRUE,
 '생년월일을 입력해 주세요.',
 NULL,
 NULL),

-- ------------------------------------------------------------
-- 2. 학업·직업 계층
-- MULTI: 여러 항목 선택 가능
-- Occupation.java의 enum 값을 선택 코드로 사용
--
-- STUDENT      : 대학생
-- JOB_SEEKER   : 취업준비생
-- EARLY_CAREER : 사회초년생
-- NONE         : 해당없음. 위 세 항목에 모두 해당하지 않을 때 단독 선택한다.
-- ------------------------------------------------------------
('OCCUPATION_GROUPS',
 '학업·직업 계층',
 'MULTI',
 TRUE,
 '해당하는 학업·직업 상태를 모두 선택해 주세요. 해당하는 항목이 없다면 ‘해당없음’만 선택해 주세요.',
 '[{"value":"STUDENT","label":"대학생"},
   {"value":"JOB_SEEKER","label":"취업준비생"},
   {"value":"EARLY_CAREER","label":"사회초년생"},
   {"value":"NONE","label":"해당없음"}]',
 NULL),

-- ------------------------------------------------------------
-- 3. 본인 무주택 여부
-- SELECT: 하나의 항목만 선택
-- HousingAnswer enum의 TRUE, FALSE, UNKNOWN 사용
--
-- TRUE    : 예
-- FALSE   : 아니오
-- UNKNOWN : 모름
-- ------------------------------------------------------------
('HOMELESS_SELF',
 '본인 무주택 여부',
 'SELECT',
 TRUE,
 '본인은 현재 무주택자인가요?',
 '[{"value":"TRUE","label":"예"},
   {"value":"FALSE","label":"아니오"},
   {"value":"UNKNOWN","label":"모름"}]',
 NULL),

-- ------------------------------------------------------------
-- 4. 가구원 무주택 여부
-- SELECT: 하나의 항목만 선택
-- 본인을 포함한 가구원 전원을 기준으로 답한다.
-- 1인 가구에서는 본인의 무주택 여부를 기준으로 답한다.
--
-- TRUE    : 가구원 모두 무주택임을 확인했다.
-- FALSE   : 가구원 중 주택을 소유한 사람이 있음을 확인했다.
-- UNKNOWN : 가구 전체가 무주택인지 판단할 정보가 부족하다.
-- ------------------------------------------------------------
('HOMELESS_HOUSEHOLD',
 '가구원 무주택 여부(본인 포함)',
 'SELECT',
 TRUE,
 '본인을 포함한 가구원 모두 무주택인가요? 1인 가구라면 본인의 무주택 여부를 선택해 주세요.',
 '[{"value":"TRUE","label":"예"},
   {"value":"FALSE","label":"아니오"},
   {"value":"UNKNOWN","label":"모름"}]',
 NULL),

-- ------------------------------------------------------------
-- 5. 가구원 수
-- NUMBER: 숫자 입력
-- 단위: 명
-- ------------------------------------------------------------
('HOUSEHOLD_SIZE',
 '가구원 수',
 'NUMBER',
 TRUE,
 '가구원 수를 입력해 주세요.',
 NULL,
 '명'),

-- ------------------------------------------------------------
-- 6. 본인 월소득
-- NUMBER: 원 단위의 정수를 입력한다. 예를 들어 2,500,000원은 2500000을 입력한다.
-- ------------------------------------------------------------
('MONTHLY_INCOME',
 '본인 월소득',
 'NUMBER',
 TRUE,
 '본인의 월소득을 입력해 주세요.',
 NULL,
 '원'),

-- ------------------------------------------------------------
-- 7. 총자산
-- NUMBER: 본인 명의와 세대 합산 금액을 각각 원 단위로 입력한다.
--
-- InputFieldService에서 다음 두 하위 입력칸을 생성한다.
-- totalAssetsSelf      : 본인 명의
-- totalAssetsHousehold : 세대 합산
--
-- DB에는 TOTAL_ASSETS 한 행만 등록한다.
-- ------------------------------------------------------------
('TOTAL_ASSETS',
 '총자산',
 'NUMBER',
 TRUE,
 '본인 명의 및 세대 합산 총자산을 입력해 주세요.',
 NULL,
 '원'),

-- ------------------------------------------------------------
-- 8. 자동차 가액
-- NUMBER: 본인 명의와 세대 합산 금액을 각각 원 단위로 입력한다.
--
-- InputFieldService에서 다음 두 하위 입력칸을 생성한다.
-- carValueSelf      : 본인 명의
-- carValueHousehold : 세대 합산
--
-- DB에는 CAR_VALUE 한 행만 등록한다.
-- ------------------------------------------------------------
('CAR_VALUE',
 '자동차 가액',
 'NUMBER',
 TRUE,
 '본인 명의 및 세대 합산 자동차 가액을 입력해 주세요.',
 NULL,
 '원'),

-- ------------------------------------------------------------
-- 9~12. 공고별 추가 질문 (is_basic = FALSE)
-- 13번은 공고의 검증된 조건이 이 입력 코드와 연결돼 있을 때만 질문을 내려 준다.
-- 회원의 혼인 여부와 상관없이 공고에 자녀 조건이 있으면 자녀 질문이 나온다(한부모가족 등).
-- REGION: 시·도, 시·군·구, 읍·면·동을 띄어 쓴 글자로 받는다. 선택지는 두지 않는다.
-- ------------------------------------------------------------
('MINOR_CHILD_COUNT',
 '미성년 자녀 수',
 'NUMBER',
 FALSE,
 '미성년 자녀는 몇 명인가요? 태아도 포함하고, 없으면 0을 입력해 주세요.',
 NULL,
 '명'),

('YOUNGEST_CHILD_BIRTH_DATE',
 '막내 자녀 출생일',
 'DATE',
 FALSE,
 '막내 자녀의 출생일을 입력해 주세요. 태아는 출산 예정일을 입력하고, 자녀가 없으면 비워 두세요.',
 NULL,
 NULL),

('SUBSCRIPTION_PAYMENT_COUNT',
 '청약통장 납입 횟수',
 'NUMBER',
 FALSE,
 '청약통장(주택청약종합저축·청약저축)에 몇 회 납입했나요? 가입하지 않았으면 0을 입력해 주세요.',
 NULL,
 '회'),

('RESIDENCE_REGION',
 '거주 지역',
 'REGION',
 FALSE,
 '주민등록상 거주지를 시·도, 시·군·구, 읍·면·동 순서로 입력해 주세요. 예: 부산광역시 수영구 광안동',
 NULL,
 NULL)

-- ------------------------------------------------------------
-- 중복 등록 방지
--
-- input_code가 이미 존재하면 새 행을 추가하지 않고
-- 해당 항목의 표시 정보와 선택지를 갱신한다.
-- ------------------------------------------------------------
    ON DUPLICATE KEY
UPDATE
    label =
VALUES (label), input_type =
VALUES (input_type), is_basic =
VALUES (is_basic), question_template =
VALUES (question_template), choice_options =
VALUES (choice_options), unit =
VALUES (unit);

-- 공고별 추가 질문의 확인 방법 안내. 회원이 값을 모를 때 어디서 확인하는지 알려 주는 자료다(입력 도움 대화).
-- check_source에는 무엇을 어디까지 확인했는지 적는다. 사이트에 다시 접속해 확인하면 checked_on을 그 날짜로 바꾼다.
UPDATE input_field
SET check_method = '대법원 전자가족관계등록시스템(efamily.scourt.go.kr) 또는 정부24(www.gov.kr)에서 가족관계증명서를 발급받아 자녀를 확인한다. 공고가 태아를 포함한다고 적은 경우 태아도 자녀 1명으로 세며, 병원에서 받은 임신진단서(임신확인서)로 확인한다.',
    check_url = 'https://efamily.scourt.go.kr',
    check_source = '전자가족관계등록시스템의 증명서발급 메뉴(가족관계증명서·기본증명서)를 사이트에 접속해 확인. 가족관계증명서·임신진단서 제출은 LH 공고문 10건의 제출서류에서 확인',
    checked_on = '2026-11-29'
WHERE input_code = 'MINOR_CHILD_COUNT';

UPDATE input_field
SET check_method = '대법원 전자가족관계등록시스템(efamily.scourt.go.kr)에서 가족관계증명서나 자녀의 기본증명서를 발급받아 출생일을 확인한다. 같은 세대에 사는 자녀는 주민등록표 등본에서도 볼 수 있다. 태아는 임신진단서(임신확인서)에 적힌 출산 예정일을 입력한다.',
    check_url = 'https://efamily.scourt.go.kr',
    check_source = '전자가족관계등록시스템의 증명서발급 메뉴(가족관계증명서·기본증명서)를 사이트에 접속해 확인. 임신진단서에 출산 예정일이 적히는지는 확인하지 못함',
    checked_on = '2026-11-29'
WHERE input_code = 'YOUNGEST_CHILD_BIRTH_DATE';

UPDATE input_field
SET check_method = '청약홈(www.applyhome.co.kr)에 로그인해 청약자격확인 → 청약통장 → 순위확인서 발급에서 납입 횟수를 확인한다. 가입한 은행의 앱이나 통장에서도 볼 수 있다. 연체하거나 건너뛴 달은 인정 횟수에서 빠질 수 있다.',
    check_url = 'https://www.applyhome.co.kr',
    check_source = '청약홈의 청약자격확인 메뉴(청약통장 가입내역, 순위확인서 발급)를 사이트에 접속해 확인. 순위확인서에 납입 횟수가 나온다는 것은 로그인이 필요해 블로그 글로만 확인',
    checked_on = '2026-11-29'
WHERE input_code = 'SUBSCRIPTION_PAYMENT_COUNT';

UPDATE input_field
SET check_method = '정부24(www.gov.kr)에서 주민등록표 등본을 발급받아 현재 주민등록 주소를 확인한다. 공고는 모집공고일 현재 주민등록이 되어 있는 주소를 본다.',
    check_url = 'https://www.gov.kr',
    check_source = '정부24의 주민등록표 등본(초본) 교부 안내에서 인터넷 신청이 되는 것을 사이트에 접속해 확인. 주민등록 주소 기준은 LH 공고문의 거주 지역 조건 문구에서 확인',
    checked_on = '2026-11-29'
WHERE input_code = 'RESIDENCE_REGION';

-- 15번 기본 판정의 조건 코드를 대응하는 프로필 입력 항목과 연결한다.
-- 각 행은 (공고 조건 코드, 사람이 읽는 이름, 비교할 입력 항목 코드) 순서다.
-- 공고별 실제 기준값은 eligibility_rule에 저장한다. 아래 행은 비교할 입력과 방법만 정의한다.
-- SH 공고 추출 시 월소득, 총자산, 자동차 가액은 원 단위로 환산한 숫자를 value_num에 저장한다.
-- 예: 표 단위가 천원이고 기준값이 3,000이면 value_num은 3000000이다.
INSERT INTO rule_field (field_code, label, input_code) VALUES
    -- 생년월일에서 모집공고일 기준 만 나이를 계산한다. MIN은 이상, MAX는 이하다.
    ('AGE_MIN', '만 나이 하한', 'BIRTH_DATE'),
    ('AGE_MAX', '만 나이 상한', 'BIRTH_DATE'),
    -- 프로필의 가구원 수를 공고의 최소 또는 최대 인원과 비교한다.
    ('HOUSEHOLD_SIZE_MIN', '가구원 수 하한', 'HOUSEHOLD_SIZE'),
    ('HOUSEHOLD_SIZE_MAX', '가구원 수 상한', 'HOUSEHOLD_SIZE'),
    -- 프로필의 본인 월소득과 공고의 본인 월소득 상한을 원 단위로 비교한다.
    ('MONTHLY_INCOME_MAX', '본인 월소득 상한', 'MONTHLY_INCOME'),
    -- 한 입력 항목 안의 본인 명의 금액과 세대 합산 금액 중 조건 코드에 맞는 값을 꺼낸다.
    ('TOTAL_ASSETS_SELF_MAX', '본인 총자산 상한', 'TOTAL_ASSETS'),
    ('TOTAL_ASSETS_HOUSEHOLD_MAX', '세대 총자산 상한', 'TOTAL_ASSETS'),
    -- 자동차 가액도 본인 명의와 세대 합산을 구분하여 각각의 상한과 비교한다.
    ('CAR_VALUE_SELF_MAX', '본인 자동차 가액 상한', 'CAR_VALUE'),
    ('CAR_VALUE_HOUSEHOLD_MAX', '세대 자동차 가액 상한', 'CAR_VALUE'),
    -- 본인과 가구원 전체의 무주택 응답을 각각 조건의 TRUE 또는 FALSE와 비교한다.
    ('HOMELESS_SELF_EQ', '본인 무주택 여부', 'HOMELESS_SELF'),
    ('HOMELESS_HOUSEHOLD_EQ', '가구원 무주택 여부', 'HOMELESS_HOUSEHOLD'),
    -- 회원이 선택한 학업·직업 상태 목록에 공고가 요구하는 코드가 포함되는지 확인한다.
    ('OCCUPATION_GROUP_EQ', '학업·직업 상태', 'OCCUPATION_GROUPS'),
    -- 회원가입에서 받은 값으로 평가하므로 가입 후 입력 항목에는 연결하지 않는다.
    ('MARITAL_STATUS_EQ', '혼인 여부', NULL),
    ('MARRIAGE_DURATION_MONTHS_MAX', '혼인 기간 상한(개월)', NULL),
    -- 공고별 추가 질문(13번)의 답과 비교한다. 태아도 자녀 1명으로 센다.
    ('MINOR_CHILD_COUNT_MIN', '미성년 자녀 수 하한', 'MINOR_CHILD_COUNT'),
    ('MINOR_CHILD_COUNT_MAX', '미성년 자녀 수 상한', 'MINOR_CHILD_COUNT'),
    -- value_text에 YYYY-MM-DD를 저장한다. 막내 자녀가 이 날짜 이후에 태어났으면 충족이다.
    -- 공고의 "6세 이하 자녀", "2년 이내 출산" 조건을 추출할 때 모집공고일 기준 날짜로 바꿔 넣는다. 태아는 출산 예정일로 답한다.
    ('YOUNGEST_CHILD_BIRTH_DATE_MIN', '막내 자녀 출생일(이 날짜 이후)', 'YOUNGEST_CHILD_BIRTH_DATE'),
    ('SUBSCRIPTION_PAYMENT_COUNT_MIN', '청약통장 납입 횟수 하한', 'SUBSCRIPTION_PAYMENT_COUNT'),
    -- value_text에 "부산광역시 수영구, 부산광역시 해운대구"처럼 지역 이름을 쉼표로 이어 저장한다. 그중 한 곳에 살면 충족이다.
    ('RESIDENCE_REGION_EQ', '거주 지역', 'RESIDENCE_REGION'),
    -- 해당하는 사람만 신청이 막히는 제한 사유(외국인, 불법양도·전대 이력, 중복 신청 등). 회원 입력과 비교하지 않는 안내용 조건이다.
    ('EXCLUSION', '신청 제한 사유', NULL),
    -- 신청을 막지 않는 안내(무주택 완화·예외, 입주 전까지 청약통장 가입 증명 등). 판정에서는 통과로 본다.
    ('INFO', '참고 사항', NULL),
    -- 목록에 없는 조건은 비교할 입력이 없어 확인 필요로 판정한다.
    ('OTHER', '기타 조건', NULL)
-- 기존 조건 코드와 충돌하면 같은 키를 대입해 저장된 이름과 입력 매핑을 보존한다.
ON DUPLICATE KEY UPDATE field_code = VALUES(field_code);

ALTER TABLE notice ADD COLUMN IF NOT EXISTS sh_details_draft LONGTEXT NULL
    COMMENT 'SH 접수 일정·공급정보 추출 초안과 원문 근거';
