ALTER TABLE organizer RENAME TO organizers;
ALTER TABLE event_request RENAME TO event_requests;
ALTER TABLE event_request_tag RENAME TO event_request_tags;
ALTER TABLE event_request_note RENAME TO event_request_notes;

ALTER TABLE organizers RENAME COLUMN name TO full_name;
ALTER TABLE organizers RENAME COLUMN contact_email TO email;
ALTER TABLE organizers ADD COLUMN phone VARCHAR(32);
UPDATE organizers SET email = lower(code) || '@concert-hall.local' WHERE email IS NULL;
UPDATE organizers SET phone = '' WHERE phone IS NULL;
ALTER TABLE organizers ALTER COLUMN email SET NOT NULL;
ALTER TABLE organizers ALTER COLUMN phone SET NOT NULL;
CREATE UNIQUE INDEX uq_organizers_email ON organizers(email);

ALTER TABLE event_requests DROP CONSTRAINT chk_event_request_expected_attendance;
ALTER TABLE event_requests RENAME COLUMN expected_attendance TO guests_count;
UPDATE event_requests SET guests_count = COALESCE(ROUND(guests_count), 100);
ALTER TABLE event_requests ALTER COLUMN guests_count TYPE INTEGER USING guests_count::INTEGER;
ALTER TABLE event_requests ALTER COLUMN guests_count SET NOT NULL;
ALTER TABLE event_requests ADD CONSTRAINT chk_event_requests_guests_count
    CHECK (guests_count BETWEEN 1 AND 1500);
ALTER TABLE event_requests ADD COLUMN event_type VARCHAR(20) NOT NULL DEFAULT 'CONCERT';
ALTER TABLE event_requests ADD CONSTRAINT chk_event_requests_event_type
    CHECK (event_type IN ('CONCERT', 'FESTIVAL', 'THEATRE', 'CONFERENCE'));
UPDATE event_requests SET event_date = CURRENT_DATE WHERE event_date IS NULL;
ALTER TABLE event_requests ALTER COLUMN event_date SET NOT NULL;

COMMENT ON COLUMN event_requests.guests_count IS 'Число гостей мероприятия из модели КР1 (1..1500)';
COMMENT ON COLUMN event_requests.event_type IS 'Тип мероприятия из модели КР1';
COMMENT ON TABLE organizers IS 'Справочник организаторов из модели КР1';

INSERT INTO organizers (id, code, full_name, email, phone, active, created_at, updated_at, version)
SELECT gen_random_uuid(), seed.code, seed.full_name, seed.email, seed.phone, TRUE, now(), now(), 0
FROM (VALUES
    ('KR1-ORG-01', 'Иванов Сергей Петрович', 'ivanov@concert-agency.ru', '+79001112233'),
    ('KR1-ORG-02', 'Смирнова Анна Викторовна', 'smirnova@artmusic.ru', '+79002223344'),
    ('KR1-ORG-03', 'Кузнецов Дмитрий Олегович', 'kuznetsov@fest.ru', '+79003334455'),
    ('KR1-ORG-04', 'Попова Елена Андреевна', 'popova@theatre-group.ru', '+79004445566'),
    ('KR1-ORG-05', 'Соколов Игорь Николаевич', 'sokolov@it-conf.ru', '+79005556677')
) AS seed(code, full_name, email, phone)
WHERE NOT EXISTS (SELECT 1 FROM organizers existing WHERE existing.code = seed.code);

INSERT INTO event_requests (id, external_id, title, description, venue, event_date, organizer_id,
                            event_type, status, guests_count, requires_equipment, risk_level, archived,
                            created_at, updated_at, version)
SELECT gen_random_uuid(), seed.external_id, seed.title, seed.title, 'Главный зал', seed.event_date,
       organizer.id, seed.event_type, seed.status, seed.guests_count, FALSE,
       CASE WHEN seed.status IN ('REJECTED', 'COMPLETED', 'CANCELLED') THEN 'NOT_APPLICABLE'
            WHEN seed.guests_count > 1000 THEN 'CRITICAL'
            WHEN seed.guests_count > 500 THEN 'HIGH'
            WHEN seed.guests_count > 100 THEN 'MEDIUM'
            ELSE 'LOW' END,
       FALSE, now(), now(), 0
FROM (VALUES
    ('KR1-REQ-01', 'Концерт симфонического оркестра', 'CONCERT', DATE '2026-05-20', 'KR1-ORG-01', 'COMPLETED', 1200),
    ('KR1-REQ-02', 'Вечер джазовой музыки', 'CONCERT', DATE '2027-02-14', 'KR1-ORG-01', 'APPROVED', 400),
    ('KR1-REQ-03', 'Концерт камерной музыки', 'CONCERT', DATE '2027-01-20', 'KR1-ORG-01', 'NEW', 250),
    ('KR1-REQ-04', 'Сольный концерт пианиста', 'CONCERT', DATE '2027-03-08', 'KR1-ORG-02', 'NEW', 600),
    ('KR1-REQ-05', 'Рождественский концерт', 'CONCERT', DATE '2026-12-25', 'KR1-ORG-02', 'APPROVED', 1400),
    ('KR1-REQ-06', 'Фестиваль рок-музыки', 'FESTIVAL', DATE '2027-06-12', 'KR1-ORG-03', 'NEW', 1500),
    ('KR1-REQ-07', 'Фестиваль народной песни', 'FESTIVAL', DATE '2026-07-01', 'KR1-ORG-03', 'CANCELLED', 900),
    ('KR1-REQ-08', 'Фестиваль электронной музыки', 'FESTIVAL', DATE '2027-08-05', 'KR1-ORG-03', 'REJECTED', 1300),
    ('KR1-REQ-09', 'Спектакль «Вишнёвый сад»', 'THEATRE', DATE '2027-04-10', 'KR1-ORG-04', 'NEW', 700),
    ('KR1-REQ-10', 'Детский спектакль «Золушка»', 'THEATRE', DATE '2026-06-01', 'KR1-ORG-04', 'COMPLETED', 500),
    ('KR1-REQ-11', 'Конференция IT-разработчиков', 'CONFERENCE', DATE '2027-05-20', 'KR1-ORG-05', 'APPROVED', 800),
    ('KR1-REQ-12', 'Форум молодых предпринимателей', 'CONFERENCE', DATE '2026-10-15', 'KR1-ORG-05', 'REJECTED', 300)
) AS seed(external_id, title, event_type, event_date, organizer_code, status, guests_count)
JOIN organizers organizer ON organizer.code = seed.organizer_code
WHERE NOT EXISTS (SELECT 1 FROM event_requests existing WHERE existing.external_id = seed.external_id);
