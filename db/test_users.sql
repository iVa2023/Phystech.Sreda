BEGIN;

INSERT INTO public.users
    (id, email, password_hash, phone, school, course, email_verified, name, is_moderator)
VALUES
    ('00000000-0000-0000-0000-000000000001', 'user01@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000001', 'FPMI', 1, TRUE, 'Иван Петров', FALSE),
    ('00000000-0000-0000-0000-000000000002', 'user02@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000002', 'LFI', 2, TRUE, 'Мария Соколова', FALSE),
    ('00000000-0000-0000-0000-000000000003', 'user03@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000003', 'FRKT', 3, TRUE, 'Алексей Кузнецов', FALSE),
    ('00000000-0000-0000-0000-000000000004', 'user04@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000004', 'FAKT', 4, TRUE, 'Анна Морозова', FALSE),
    ('00000000-0000-0000-0000-000000000005', 'user05@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000005', 'FEFM', 1, TRUE, 'Дмитрий Волков', FALSE),
    ('00000000-0000-0000-0000-000000000006', 'user06@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000006', 'FBMF', 2, TRUE, 'Елена Новикова', FALSE),
    ('00000000-0000-0000-0000-000000000007', 'user07@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000007', 'VSHPI', 5, TRUE, 'Сергей Лебедев', FALSE),
    ('00000000-0000-0000-0000-000000000008', 'user08@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000008', 'KNT', 6, TRUE, 'Ольга Козлова', FALSE),
    ('00000000-0000-0000-0000-000000000009', 'user09@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000009', 'FBVT', 3, TRUE, 'Никита Орлов', FALSE),
    ('00000000-0000-0000-0000-000000000010', 'moderator@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000010', 'VSHSI', 4, TRUE, 'Павел Зайцев', TRUE)
ON CONFLICT DO NOTHING;

INSERT INTO public.tasks
    (id, customer_id, assignee_id, title, description, category, deadline_at, room,
     required_skills, reward_kind, price, barter_description, status, submitted_at, completed_at)
VALUES
    ('00000000-0000-0000-0000-000000000101',
     '00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000002',
     'Помочь с лабораторной по Java', 'Разобрать коллекции и исключения перед сдачей.', 'Учёба',
     CURRENT_TIMESTAMP - INTERVAL '2 days', '6-412',
     ARRAY['JAVA'], 'PAID', 500, NULL, 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '3 days', CURRENT_TIMESTAMP - INTERVAL '2 days'),
    ('00000000-0000-0000-0000-000000000102',
     '00000000-0000-0000-0000-000000000003', NULL,
     'Починить настольную лампу', 'Лампа мигает и гаснет, нужно найти причину.', 'Ремонт и техника',
     CURRENT_TIMESTAMP + INTERVAL '7 days', '2-118',
     ARRAY['ELECTRONICS_REPAIR'], 'PAID', 300, NULL, 'OPEN',
     NULL, NULL),
    ('00000000-0000-0000-0000-000000000103',
     '00000000-0000-0000-0000-000000000004', NULL,
     'Сфотографировать для анкеты', 'Нужно несколько портретных фотографий на улице.', 'Фото и дизайн',
     CURRENT_TIMESTAMP + INTERVAL '10 days', NULL,
     ARRAY['PHOTOGRAPHY'], 'BARTER', NULL, 'Отдам настольную игру или помогу с матанализом', 'OPEN',
     NULL, NULL),
    ('00000000-0000-0000-0000-000000000104',
     '00000000-0000-0000-0000-000000000005', NULL,
     'Перенести вещи на другой этаж', 'Три коробки и стул, с третьего этажа на пятый.', 'Быт и переезд',
     CURRENT_TIMESTAMP + INTERVAL '3 days', '8-305',
     ARRAY['MOVING_HELP'], 'FREE', NULL, NULL, 'OPEN',
     NULL, NULL)
ON CONFLICT DO NOTHING;

COMMIT;
