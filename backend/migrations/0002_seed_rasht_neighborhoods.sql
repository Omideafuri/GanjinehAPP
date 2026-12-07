-- 0002_seed_rasht_neighborhoods.sql
-- Official Rasht, Gilan neighborhood reference catalog (coordinates are neighborhood centroids)

INSERT OR IGNORE INTO neighborhoods (id, city, name_fa, name_normalized, latitude, longitude, image_url, created_at)
VALUES
    ('golsar', 'rasht', 'گلسار', 'گلسار', 37.2952, 49.5753, NULL, '2026-12-07T00:00:00.000Z'),
    ('manzarieh', 'rasht', 'منظریه', 'منظریه', 37.2665, 49.5892, NULL, '2026-12-07T00:00:00.000Z'),
    ('moallem', 'rasht', 'بلوار معلم', 'بلوار معلم', 37.2798, 49.5764, NULL, '2026-12-07T00:00:00.000Z'),
    ('deylaman', 'rasht', 'دیلمان', 'دیلمان', 37.3025, 49.5890, NULL, '2026-12-07T00:00:00.000Z'),
    ('rashtian', 'rasht', 'رشتیان', 'رشتیان', 37.2830, 49.5585, NULL, '2026-12-07T00:00:00.000Z'),
    ('lakani', 'rasht', 'لاکانی', 'لاکانی', 37.2735, 49.5830, NULL, '2026-12-07T00:00:00.000Z'),
    ('bistoon', 'rasht', 'بیستون', 'بیستون', 37.2810, 49.5715, NULL, '2026-12-07T00:00:00.000Z'),
    ('motahari', 'rasht', 'مطهری', 'مطهری', 37.2762, 49.5880, NULL, '2026-12-07T00:00:00.000Z');
