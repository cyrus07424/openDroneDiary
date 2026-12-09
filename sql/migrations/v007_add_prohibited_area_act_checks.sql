-- v007_add_prohibited_area_act_checks.sql
-- 小型無人機等飛行禁止法の飛行前確認項目の列を追加する（PostgreSQL用）
-- アプリ起動時の SchemaUtils.createMissingTablesAndColumns でも同じ列が足される。
-- 既存環境ではどちらか一方で足りる。

ALTER TABLE FlightLogs ADD COLUMN IF NOT EXISTS prohibited_area_act_checks VARCHAR(500) NULL;
