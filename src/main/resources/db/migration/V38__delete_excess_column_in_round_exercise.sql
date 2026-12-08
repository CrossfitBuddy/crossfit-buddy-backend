-- Удаление неиспользуемых столбцов из таблицы round_exercise 
ALTER TABLE round_exercise DROP COLUMN weight_kg;
ALTER TABLE round_exercise DROP COLUMN duration_seconds;
ALTER TABLE round_exercise DROP COLUMN distance_meters;
ALTER TABLE round_exercise DROP COLUMN height_cm;
