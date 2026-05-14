-- ✅ 개발 초반 연결/테스트용 테이블 (epoch ms 정책)
CREATE TABLE IF NOT EXISTS health_check (
  id SERIAL PRIMARY KEY,
  created_at BIGINT NOT NULL
);

INSERT INTO health_check(created_at)
VALUES ((EXTRACT(EPOCH FROM NOW()) * 1000)::BIGINT);

