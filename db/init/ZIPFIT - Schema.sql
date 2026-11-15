-- 집핏(ZIPFIT) 데이터베이스 (영문 이름 + 한글 COMMENT)

CREATE TABLE review_log (
   review_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '검수 번호',
   notice_id   BIGINT   NOT NULL   COMMENT '공고 번호',
   rule_id   BIGINT   NULL   COMMENT '수정한 조건 번호',
   admin_id   BIGINT   NULL   COMMENT '검수 관리자',
   before_value   TEXT   NULL   COMMENT '수정 전 값',
   after_value   TEXT   NULL   COMMENT '수정 후 값',
   result_status   VARCHAR(30)   NULL   COMMENT '검수 결과',
   reviewed_at   DATETIME   NULL   COMMENT '검수 일시',
   PRIMARY KEY (review_id)
) COMMENT='관리자 검수 이력';

CREATE TABLE rule_field (
   field_code   VARCHAR(40)   NOT NULL   COMMENT '조건 코드',
   label   VARCHAR(50)   NULL   COMMENT '화면 표시 이름',
   input_code   VARCHAR(40)   NULL   COMMENT '비교할 입력 코드',
   PRIMARY KEY (field_code)
) COMMENT='조건 항목';

CREATE TABLE notification_interest (
   interest_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '관심 번호',
   user_id   BIGINT   NOT NULL   COMMENT '회원 번호',
   region   VARCHAR(50)   NOT NULL   DEFAULT 'ALL'   COMMENT '관심 지역',
   supply_type   VARCHAR(40)   NOT NULL   DEFAULT 'ALL'   COMMENT '관심 공급 유형',
   PRIMARY KEY (interest_id),
   UNIQUE KEY uk_notification_interest (user_id, region, supply_type)
) COMMENT='알림 관심 조건';

CREATE TABLE supply_unit (
   supply_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '공급 번호',
   notice_id   BIGINT   NULL   COMMENT '공고 번호',
   house_type   VARCHAR(50)   NULL   COMMENT '주택형',
   supply_count   INT   NULL   COMMENT '공급 호수',
   location   VARCHAR(200)   NULL   COMMENT '소재지',
   sbd_lgo_nm   VARCHAR(100)   NULL   COMMENT '단지명',
   PRIMARY KEY (supply_id)
) COMMENT='공급정보';

CREATE TABLE extraction_run (
   run_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '실행 번호',
   notice_id   BIGINT   NULL   COMMENT '공고 번호',
   model   VARCHAR(30)   NULL   COMMENT '사용 모델',
   stage   VARCHAR(10)   NULL   COMMENT '추출 단계',
   result   VARCHAR(10)   NULL   COMMENT '검증 결과',
   input_tokens   INT   NULL   COMMENT '입력 토큰 수',
   output_tokens   INT   NULL   COMMENT '출력 토큰 수',
   created_at   DATETIME   NULL   COMMENT '실행 일시',
   PRIMARY KEY (run_id)
) COMMENT='추출 실행 기록';

CREATE TABLE chat_session (
   session_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '대화 번호',
   user_id   BIGINT   NOT NULL   COMMENT '회원 번호',
   conversation_type   VARCHAR(20)   NOT NULL   DEFAULT 'NOTICE'   COMMENT '대화 종류(공고/입력 도움)',
   notice_id   BIGINT   NULL   COMMENT '공고 번호(공고 대화일 때)',
   created_at   DATETIME   NULL   COMMENT '대화 시작 일시',
   PRIMARY KEY (session_id)
) COMMENT='챗봇 대화';

CREATE TABLE notification_setting (
   user_id   BIGINT   NOT NULL   COMMENT '회원 번호',
   new_notice_yn   BOOLEAN   NULL   COMMENT '새 공고 알림 여부',
   recommend_yn   BOOLEAN   NULL   COMMENT '추천 알림 여부',
   channel   VARCHAR(10)   NULL   COMMENT '수신 채널',
   contact   VARCHAR(100)   NULL   COMMENT '수신 주소',
   consent_at   DATETIME   NULL   COMMENT '알림 동의 시각',
   PRIMARY KEY (user_id)
) COMMENT='알림 설정';

CREATE TABLE chat_message (
   message_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '메시지 번호',
   session_id   BIGINT   NOT NULL   COMMENT '대화 번호',
   role   VARCHAR(10)   NULL   COMMENT '보낸 쪽',
   content   TEXT   NULL   COMMENT '메시지 내용',
   model   VARCHAR(30)   NULL   COMMENT '답변 모델',
   input_tokens   INT   NULL   COMMENT '입력 토큰 수',
   output_tokens   INT   NULL   COMMENT '출력 토큰 수',
   created_at   DATETIME   NULL   COMMENT '보낸 일시',
   PRIMARY KEY (message_id)
) COMMENT='챗봇 메시지';

CREATE TABLE user_profile (
   user_id   BIGINT   NOT NULL   COMMENT '회원 번호',
   birth_date   DATE   NULL   COMMENT '생년월일',
   occupation_groups   JSON   NULL   COMMENT '학업·직업 계층(복수 선택 목록)',
   homeless_self_yn   VARCHAR(7)   NULL   COMMENT '본인 무주택 응답 코드(TRUE/FALSE/UNKNOWN)',
   homeless_household_yn   VARCHAR(7)   NULL   COMMENT '본인을 포함한 가구의 무주택 응답 코드(TRUE/FALSE/UNKNOWN)',
   household_size   TINYINT   NULL   COMMENT '가구원 수',
   monthly_income   VARCHAR(255)   NULL   COMMENT '본인 월소득(암호화)',
   total_assets_self   VARCHAR(255)   NULL   COMMENT '총자산 본인 명의(암호화)',
   total_assets_household   VARCHAR(255)   NULL   COMMENT '총자산 세대 합산(암호화)',
   car_value_self   VARCHAR(255)   NULL   COMMENT '자동차 가액 본인 명의(암호화)',
   car_value_household   VARCHAR(255)   NULL   COMMENT '자동차 가액 세대 합산(암호화)',
   updated_at   DATETIME   NULL   COMMENT '수정 일시',
   PRIMARY KEY (user_id)
) COMMENT='회원 기본 정보';

CREATE TABLE notification_log (
   noti_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '알림 번호',
   user_id   BIGINT   NULL   COMMENT '수신 회원',
   notice_id   BIGINT   NULL   COMMENT '알린 공고',
   noti_type   VARCHAR(20)   NULL   COMMENT '알림 종류',
   status   VARCHAR(20)   NULL   COMMENT '발송 결과',
   sent_at   DATETIME   NULL   COMMENT '발송 일시',
   PRIMARY KEY (noti_id),
   UNIQUE KEY uk_notification_log_once (user_id, notice_id, noti_type)
) COMMENT='알림 발송 이력';

CREATE TABLE notice (
   notice_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '공고 번호',
   source   VARCHAR(10)   NULL   COMMENT '출처 기관',
   pan_id   VARCHAR(30)   NULL   COMMENT '공고 식별번호',
   upp_ais_tp_cd   VARCHAR(5)   NULL   COMMENT '공고 유형 코드',
   ais_tp_cd   VARCHAR(5)   NULL   COMMENT '세부 유형 코드',
   spl_inf_tp_cd   VARCHAR(5)   NULL   COMMENT '공급정보 구분 코드',
   ccr_cnnt_sys_ds_cd   VARCHAR(5)   NULL   COMMENT '연계시스템 구분 코드',
   supply_type   VARCHAR(40)   NULL   COMMENT '공급 유형',
   title   VARCHAR(300)   NULL   COMMENT '공고명',
   region   VARCHAR(50)   NULL   COMMENT '지역',
   notice_date   DATETIME   NULL   COMMENT '모집공고일',
   post_date   DATETIME   NULL   COMMENT '게시일',
   close_date   DATETIME   NULL   COMMENT '공고 마감일',
   apply_start_date   DATETIME   NULL   COMMENT '접수 시작일',
   apply_end_date   DATETIME   NULL   COMMENT '접수 마감일',
   apply_method   VARCHAR(50)   NULL   COMMENT '신청 방식',
   status   VARCHAR(20)   NULL   COMMENT '공고 상태',
   is_correction   BOOLEAN   NULL   COMMENT '정정공고 여부',
   original_notice_id   BIGINT   NULL   COMMENT '원 공고 번호(정정공고일 때)',
   detail_url   VARCHAR(500)   NULL   COMMENT '상세 주소',
   first_seen_at   DATETIME   NULL   COMMENT '최초 수집 일시',
   extract_status   VARCHAR(30)   NULL   COMMENT '추출 상태',
   updated_at   DATETIME   NULL   COMMENT '수정 일시',
   PRIMARY KEY (notice_id),
   UNIQUE KEY uk_notice_external_id (pan_id)
) COMMENT='공고';

CREATE TABLE notice_file (
   file_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '파일 번호',
   notice_id   BIGINT   NULL   COMMENT '공고 번호',
   file_role   VARCHAR(30)   NULL   COMMENT '파일 종류',
   file_name   VARCHAR(300)   NULL   COMMENT '파일명',
   file_url   VARCHAR(500)   NULL   COMMENT '파일 주소',
   server_path   VARCHAR(500)   NULL   COMMENT '서버 보관 경로(검수용 원본)',
   delete_after   DATE   NULL   COMMENT '삭제 예정일(마감 후 1년)',
   PRIMARY KEY (file_id)
) COMMENT='공고 첨부파일';

CREATE TABLE user_answer (
   answer_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '답변 번호',
   user_id   BIGINT   NOT NULL   COMMENT '회원 번호',
   input_code   VARCHAR(40)   NOT NULL   COMMENT '입력 코드',
   notice_id   BIGINT   NULL   COMMENT '답한 공고 번호',
   answer_value   VARCHAR(255)   NULL   COMMENT '답한 값(장애·임신 암호화)',
   answered_at   DATETIME   NULL   COMMENT '답한 날짜',
   consent_at   DATETIME   NULL   COMMENT '저장 동의 일자',
   PRIMARY KEY (answer_id)
) COMMENT='공고별 추가 답변';

CREATE TABLE income_standard (
   std_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '기준 번호',
   std_year   SMALLINT   NULL   COMMENT '기준 연도',
   basis   VARCHAR(20)   NULL   COMMENT '소득 기준 종류',
   household_size   TINYINT   NULL   COMMENT '가구원 수',
   amount_100pct   BIGINT   NULL   COMMENT '100% 기준 월소득',
   PRIMARY KEY (std_id),
   UNIQUE KEY uk_income_standard (std_year, basis, household_size)
) COMMENT='소득 기준표';

CREATE TABLE eligibility_rule (
   rule_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '조건 번호',
   notice_id   BIGINT   NULL   COMMENT '공고 번호',
   run_id   BIGINT   NULL   COMMENT '추출 실행 번호',
   segment   VARCHAR(20)   NULL   COMMENT '대상 계층',
   rank_no   TINYINT   NULL   COMMENT '순위',
   field_code   VARCHAR(40)   NULL   COMMENT '조건 코드',
   household_size   TINYINT   NULL   COMMENT '가구원 수',
   value_state   VARCHAR(20)   NULL   COMMENT '값 상태',
   value_num   DECIMAL(15, 2)   NULL   COMMENT '숫자 값',
   value_text   VARCHAR(200)   NULL   COMMENT '문장 값',
   income_basis   VARCHAR(20)   NULL   COMMENT '소득 기준 종류',
   addon_kind   VARCHAR(20)   NULL   COMMENT '가산 구분',
   child_tier   TINYINT   NULL   COMMENT '자녀 수 구간',
   quote   TEXT   NULL   COMMENT '원문 근거',
   quote_page   SMALLINT   NULL   COMMENT '근거 쪽수',
   verified_yn   BOOLEAN   NULL   COMMENT '검증 통과 여부',
   PRIMARY KEY (rule_id)
) COMMENT='공고별 자격 조건';

CREATE TABLE users (
   user_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '회원 번호',
   email   VARCHAR(100)   NULL   COMMENT '이메일',
   password_hash   VARCHAR(255)   NULL   COMMENT '비밀번호(암호화)',
   name   VARCHAR(50)   NULL   COMMENT '이름',
   marital_status   VARCHAR(20)   NOT NULL   COMMENT '혼인 여부(미혼/예비신혼/기혼)',
   marriage_date   DATE   NULL   COMMENT '혼인일(기혼일 때만)',
   role   VARCHAR(10)   NOT NULL   DEFAULT 'USER'   COMMENT '회원 구분(사용자, 관리자)',
   privacy_consent_at   DATETIME   NULL   COMMENT '개인정보 동의 시각',
   created_at   DATETIME   NULL   COMMENT '가입 일시',
   PRIMARY KEY (user_id),
   UNIQUE KEY uk_users_email (email)
) COMMENT='회원';

CREATE TABLE refresh_token (
   token_id   BIGINT   NOT NULL AUTO_INCREMENT   COMMENT '토큰 번호',
   user_id   BIGINT   NOT NULL   COMMENT '회원 번호',
   token_hash   CHAR(64)   NOT NULL   COMMENT '리프레시 토큰 해시(SHA-256)',
   expires_at   DATETIME   NOT NULL   COMMENT '만료 일시',
   created_at   DATETIME   NOT NULL   COMMENT '발급 일시',
   PRIMARY KEY (token_id),
   UNIQUE KEY uk_refresh_token_hash (token_hash)
) COMMENT='리프레시 토큰';

CREATE TABLE input_field (
   input_code   VARCHAR(40)   NOT NULL   COMMENT '입력 코드',
   label   VARCHAR(50)   NULL   COMMENT '화면 표시 이름',
   input_type   VARCHAR(10)   NULL   COMMENT '입력 형식: 숫자/날짜/선택/예·아니오',
   is_basic   BOOLEAN   NULL   COMMENT '기본 항목 여부',
   check_method   TEXT   NULL   COMMENT '확인 방법',
   check_url   VARCHAR(500)   NULL   COMMENT '확인 사이트 주소',
   check_source   VARCHAR(200)   NULL   COMMENT '확인 방법 출처',
   checked_on   DATE   NULL   COMMENT '확인 일자',
   question_template   VARCHAR(300)   NULL   COMMENT '질문 문구 틀',
   choice_options   VARCHAR(500)   NULL   COMMENT '버튼 선택지',
   unit   VARCHAR(20)   NULL   COMMENT '단위',
   PRIMARY KEY (input_code)
) COMMENT='입력 항목';

ALTER TABLE notification_setting ADD CONSTRAINT fk_notification_setting_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE user_profile ADD CONSTRAINT fk_user_profile_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE notification_interest ADD CONSTRAINT fk_notification_interest_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE user_answer ADD CONSTRAINT fk_user_answer_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE user_answer ADD CONSTRAINT fk_user_answer_input_field FOREIGN KEY (input_code) REFERENCES input_field (input_code);
ALTER TABLE user_answer ADD CONSTRAINT fk_user_answer_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id) ON DELETE CASCADE;
ALTER TABLE notice_file ADD CONSTRAINT fk_notice_file_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE supply_unit ADD CONSTRAINT fk_supply_unit_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE extraction_run ADD CONSTRAINT fk_extraction_run_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE eligibility_rule ADD CONSTRAINT fk_eligibility_rule_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE eligibility_rule ADD CONSTRAINT fk_eligibility_rule_extraction_run FOREIGN KEY (run_id) REFERENCES extraction_run (run_id);
ALTER TABLE eligibility_rule ADD CONSTRAINT fk_eligibility_rule_rule_field FOREIGN KEY (field_code) REFERENCES rule_field (field_code);
ALTER TABLE rule_field ADD CONSTRAINT fk_rule_field_input_field FOREIGN KEY (input_code) REFERENCES input_field (input_code);
ALTER TABLE review_log ADD CONSTRAINT fk_review_log_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE review_log ADD CONSTRAINT fk_review_log_eligibility_rule FOREIGN KEY (rule_id) REFERENCES eligibility_rule (rule_id) ON DELETE SET NULL;
ALTER TABLE review_log ADD CONSTRAINT fk_review_log_users FOREIGN KEY (admin_id) REFERENCES users (user_id) ON DELETE SET NULL;
ALTER TABLE notification_log ADD CONSTRAINT fk_notification_log_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE notification_log ADD CONSTRAINT fk_notification_log_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE chat_session ADD CONSTRAINT fk_chat_session_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;
ALTER TABLE chat_session ADD CONSTRAINT fk_chat_session_notice FOREIGN KEY (notice_id) REFERENCES notice (notice_id);
ALTER TABLE chat_message ADD CONSTRAINT fk_chat_message_chat_session FOREIGN KEY (session_id) REFERENCES chat_session (session_id) ON DELETE CASCADE;
ALTER TABLE refresh_token ADD CONSTRAINT fk_refresh_token_users FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE;

CREATE INDEX idx_rule_notice ON eligibility_rule (notice_id);
CREATE INDEX idx_notice_status_deadline ON notice (status, close_date);
CREATE INDEX idx_answer_user_field ON user_answer (user_id, input_code);