BEGIN;
SET LOCAL TIME ZONE 'Europe/Moscow';

-- Вспомогательные функции, живут только до конца загрузки файла

CREATE OR REPLACE FUNCTION pg_temp.id(n integer) RETURNS uuid LANGUAGE sql
    AS $$ SELECT ('00000000-0000-0000-0000-' || lpad(n::text, 12, '0'))::uuid $$;
CREATE OR REPLACE FUNCTION pg_temp.day_at(day_offset integer, clock text) RETURNS timestamptz LANGUAGE sql
    AS $$ SELECT (CURRENT_DATE + day_offset + clock::time)::timestamptz $$;
CREATE OR REPLACE FUNCTION pg_temp.period(first_day integer, last_day integer) RETURNS jsonb LANGUAGE sql
    AS $$ SELECT jsonb_build_object('from', CURRENT_DATE + first_day, 'until', CURRENT_DATE + last_day) $$;
CREATE OR REPLACE FUNCTION pg_temp.dates(first_day integer, last_day integer) RETURNS text LANGUAGE sql
    AS $$ SELECT CASE WHEN first_day = last_day THEN 'на ' || to_char(CURRENT_DATE + first_day, 'DD.MM')
                      ELSE 'с ' || to_char(CURRENT_DATE + first_day, 'DD.MM')
                           || ' по ' || to_char(CURRENT_DATE + last_day, 'DD.MM') END $$;
CREATE OR REPLACE FUNCTION pg_temp.millis(moment timestamptz) RETURNS bigint LANGUAGE sql
    AS $$ SELECT (extract(epoch FROM moment) * 1000)::bigint $$;
CREATE OR REPLACE FUNCTION pg_temp.applicant(n integer, message text) RETURNS jsonb LANGUAGE sql
    AS $$ SELECT jsonb_build_object('userId', pg_temp.id(n), 'message', message) $$;

-- Пользователи

INSERT INTO public.users (id, email, password_hash, phone, school, course, email_verified, name, is_moderator)
SELECT pg_temp.id(u.n), u.email,
       '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
       u.phone, u.school, u.course, TRUE, u.name, u.n = 10
FROM (VALUES
    (1, 'user01@phystech.edu', '+79000000001', 'FPMI', 1, 'Иван Петров'),
    (2, 'user02@phystech.edu', '+79000000002', 'LFI', 2, 'Мария Соколова'),
    (3, 'user03@phystech.edu', '+79000000003', 'FRKT', 3, 'Алексей Кузнецов'),
    (4, 'user04@phystech.edu', '+79000000004', 'FAKT', 4, 'Анна Морозова'),
    (5, 'user05@phystech.edu', '+79000000005', 'FEFM', 1, 'Дмитрий Волков'),
    (6, 'user06@phystech.edu', '+79000000006', 'FBMF', 2, 'Елена Новикова'),
    (7, 'user07@phystech.edu', '+79000000007', 'VSHPI', 5, 'Сергей Лебедев'),
    (8, 'user08@phystech.edu', '+79000000008', 'KNT', 6, 'Ольга Козлова'),
    (9, 'user09@phystech.edu', '+79000000009', 'FBVT', 3, 'Никита Орлов'),
    (10, 'moderator@phystech.edu', '+79000000010', 'VSHSI', 4, 'Павел Зайцев'),
    (11, 'user11@phystech.edu', '+79000000011', 'FPMI', 2, 'Артём Смирнов'),
    (12, 'user12@phystech.edu', '+79000000012', 'LFI', 3, 'Полина Васильева'),
    (13, 'user13@phystech.edu', '+79000000013', 'FRKT', 4, 'Кирилл Фёдоров'),
    (14, 'user14@phystech.edu', '+79000000014', 'FBMF', 1, 'Дарья Михайлова'),
    (15, 'user15@phystech.edu', '+79000000015', 'FAKT', 2, 'Егор Павлов'),
    (16, 'user16@phystech.edu', '+79000000016', 'VSHM', 3, 'Софья Николаева'),
    (18, 'user18@phystech.edu', '+79000000018', 'FEFM', 5, 'Виктория Семёнова'),
    (19, 'user19@phystech.edu', '+79000000019', 'SHIR', 2, 'Тимур Галиев'),
    (20, 'user20@phystech.edu', '+79000000020', 'PISH_FALT', 1, 'Ксения Романова')
) AS u(n, email, phone, school, course, name)
ON CONFLICT DO NOTHING;

INSERT INTO public.users
    (id, email, password_hash, phone, school, course, email_verified, name, is_moderator,
     blocked_at, blocked_by, block_reason)
VALUES
    (pg_temp.id(17), 'user17@phystech.edu',
     '$argon2id$v=19$m=65536,t=3,p=1$XHGNhgXqOb9uF5IoSvAYYg$E6yQ7hAWNlCIPn39AxahMgLoWHKP4zr2QQw0NVmQ8wU',
     '+79000000017', 'KNT', 1, TRUE, 'Максим Алексеев', FALSE,
     CURRENT_TIMESTAMP - INTERVAL '4 days', pg_temp.id(10),
     'Не вернул вещь после аренды и перестал выходить на связь')
ON CONFLICT DO NOTHING;

-- Профили личного кабинета (у user20 профиля нет: он создастся при первом входе)

UPDATE public.users AS u
SET profile = jsonb_build_object(
        'userId', u.id,
        'fullName', u.name,
        'phystechEmail', u.email,
        'emailVerified', TRUE,
        'standing', CASE WHEN p.n = 15
            THEN '{"status": "RESTRICTED", "reason": "Дважды отменил своё событие в последний момент",
                   "activeRestrictions": ["CANNOT_ORGANIZE_EVENTS"]}'::jsonb
            ELSE '{"status": "NORMAL", "reason": "", "activeRestrictions": []}'::jsonb END,
        'roles', CASE p.n
            WHEN 10 THEN '["STUDENT", "MODERATOR"]'::jsonb
            WHEN 18 THEN '["STUDENT", "EVENT_ORGANIZER"]'::jsonb
            ELSE '["STUDENT"]'::jsonb END,
        'contactInfo', jsonb_build_object('telegramHandle', p.telegram, 'phoneNumber', p.phone,
                                          'completeForDeals', p.telegram <> '' OR p.phone <> ''),
        'location', jsonb_build_object('buildingOrBlock', p.building, 'roomNumber', p.room,
                                       'specified', p.building <> '' AND p.room <> ''),
        'skills', to_jsonb(p.skills),
        'skillsDescription', p.about,
        'trustTokens', 0)
FROM (VALUES
    (1, '@ivan_petrov', '+79000000001', 'общежитие 6', '412', '{JAVA}'::text[],
     'Пишу на Java, помогаю с лабами первого курса.'),
    (2, '@masha_sokolova', '+79000000002', 'общежитие 4', '210', '{MATH_TUTORING,PHYSICS_TUTORING}',
     'Объясняю матанализ и общую физику, готовлю к контрольным.'),
    (3, '@kuznetsov_al', '+79000000003', 'общежитие 2', '118', '{CPP,PYTHON}',
     'Олимпиадное программирование, могу помочь со скриптами.'),
    (4, '@anya_morozova', '+79000000004', 'общежитие 7', '516', '{MATH_TUTORING,DESIGN_SVG}',
     'Линейная алгебра и простая вёрстка афиш.'),
    (5, '@dima_volkov', '+79000000005', 'общежитие 8', '305', '{MOVING_HELP}',
     'Есть тележка, помогу с переездом внутри кампуса.'),
    (6, '@lena_novikova', '', 'общежитие 3', '221', '{PHOTOGRAPHY}',
     'Снимаю на зеркалку, могу сделать портрет.'),
    (7, '@lebedev_s', '+79000000007', 'общежитие 1', '207', '{JAVA,ELECTRONICS_REPAIR}',
     'Чиню мелкую технику, паяльник свой.'),
    (8, '@olga_kozlova', '+79000000008', 'общежитие 10', '1012', '{PYTHON,MATH_TUTORING}',
     'Анализ данных на Python, теория вероятностей.'),
    (9, '@nikita_orlov', '+79000000009', 'общежитие 6', '315', '{MOVING_HELP}',
     'Бегаю по утрам, помогаю донести тяжёлое.'),
    (10, '@zaitsev_moderator', '+79000000010', 'общежитие 11', '803', '{}',
     'Модератор Физтех.Среды. Пишите, если что-то не так с объявлением.'),
    (11, '@artem_smirnov', '+79000000011', 'общежитие 7', '302', '{JAVA,PYTHON,CPP}',
     'Пишу бэкенд, помогаю с курсовыми и скриптами. Объясняю Git.'),
    (12, '@polina_vas', '+79000000012', 'общежитие 4', '515', '{MATH_TUTORING,PHYSICS_TUTORING}',
     'Готовлю к коллоквиумам по матанализу и термодинамике.'),
    (13, '@kirill_fedorov', '+79000000013', 'общежитие 2', '401', '{ELECTRONICS_REPAIR,PRINTING_3D}',
     'Паяю, чиню зарядки и наушники, печатаю на 3D-принтере.'),
    (14, '@dasha_mikh', '', '', '', '{}', ''),
    (15, '@egor_pavlov', '+79000000015', 'общежитие 8', '112', '{MOVING_HELP}',
     'Помогу с переездом и сборкой мебели.'),
    (16, '@sofia_nik', '+79000000016', 'общежитие 9', '609', '{PHOTOGRAPHY,DESIGN_SVG}',
     'Фотографирую и делаю презентации, веду мастер-классы.'),
    (17, '@max_alekseev', '+79000000017', 'общежитие 12', '204', '{PYTHON}', ''),
    (18, '@vika_semenova', '+79000000018', 'общежитие 3', '318', '{}',
     'Организую квизы и вечера в общежитии.'),
    (19, '@timur_galiev', '+79000000019', 'общежитие 1', '110', '{}',
     'Сдаю в аренду велосипед и всякое полезное.')
) AS p(n, telegram, phone, building, room, skills, about)
WHERE u.id = pg_temp.id(p.n) AND u.profile IS NULL;

-- Задания без исполнителя: открытые, открытые снова, снятые с публикации

INSERT INTO public.tasks
    (id, customer_id, title, description, category, deadline_at, room, required_skills, min_rating,
     reward_kind, price, barter_description, status, created_at, applications, invitations, hidden_reason)
VALUES
    (pg_temp.id(102), pg_temp.id(3), 'Починить настольную лампу',
     'Лампа мигает и гаснет, нужно найти причину.', 'Ремонт и техника',
     pg_temp.day_at(7, '21:00'), '2-118', '{ELECTRONICS_REPAIR}', NULL, 'PAID', 300, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '2 days',
     jsonb_build_array(pg_temp.applicant(13, 'Могу сегодня вечером, паяльник и тестер есть'),
                       pg_temp.applicant(9, '')),
     jsonb_build_array(pg_temp.id(7)), NULL),
    (pg_temp.id(103), pg_temp.id(4), 'Сфотографировать для анкеты',
     'Нужно несколько портретных фотографий на улице.', 'Фото и дизайн',
     pg_temp.day_at(10, '18:00'), NULL, '{PHOTOGRAPHY}', NULL, 'BARTER', NULL,
     'Отдам настольную игру или помогу с матанализом', 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '3 days',
     jsonb_build_array(pg_temp.applicant(16, 'Сниму у пруда, обработка в подарок')), '[]', NULL),
    (pg_temp.id(104), pg_temp.id(5), 'Перенести вещи на другой этаж',
     'Три коробки и стул, с третьего этажа на пятый.', 'Быт и переезд',
     pg_temp.day_at(3, '12:00'), '8-305', '{MOVING_HELP}', NULL, 'FREE', NULL, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '1 day',
     jsonb_build_array(pg_temp.applicant(15, 'Помогу, живу в этом же общежитии'),
                       pg_temp.applicant(11, 'Могу в субботу утром')), '[]', NULL),
    (pg_temp.id(105), pg_temp.id(2), 'Объяснить ряды Тейлора',
     'Разобрать три задачи из задания по матанализу.', 'Учёба',
     pg_temp.day_at(5, '20:00'), '4-210', '{MATH_TUTORING}', NULL, 'PAID', 400, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '2 days',
     jsonb_build_array(pg_temp.applicant(12, 'Разберём за час, могу в читальном зале')),
     jsonb_build_array(pg_temp.id(4)), NULL),
    (pg_temp.id(106), pg_temp.id(6), 'Написать скрипт на Python',
     'Посчитать среднее по таблице измерений и построить график.', 'Программирование',
     pg_temp.day_at(6, '23:00'), NULL, '{PYTHON}', NULL, 'PAID', 700, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '3 days',
     jsonb_build_array(pg_temp.applicant(11, 'Сделаю на pandas и matplotlib за вечер'),
                       pg_temp.applicant(1, 'Только начинаю, но разберусь'),
                       pg_temp.applicant(9, '')), '[]', NULL),
    (pg_temp.id(107), pg_temp.id(7), 'Напечатать крепление на 3D-принтере',
     'Модель готова, нужна одна деталь из пластика.', 'Ремонт и техника',
     pg_temp.day_at(9, '20:00'), '1-207', '{PRINTING_3D}', NULL, 'BARTER', NULL, 'Угощу пиццей', 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '4 days', '[]', jsonb_build_array(pg_temp.id(13)), NULL),
    (pg_temp.id(108), pg_temp.id(8), 'Нарисовать афишу для концерта',
     'Нужна афиша формата А3 в векторе.', 'Фото и дизайн',
     pg_temp.day_at(12, '20:00'), NULL, '{DESIGN_SVG}', NULL, 'PAID', NULL, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '2 days',
     jsonb_build_array(pg_temp.applicant(16, 'Покажу портфолио, сделаю два варианта')), '[]', NULL),
    (pg_temp.id(109), pg_temp.id(9), 'Составить компанию на пробежке',
     'Бегаю по утрам вокруг стадиона, ищу напарника.', 'Спорт и досуг',
     pg_temp.day_at(4, '08:00'), NULL, '{}', NULL, 'FREE', NULL, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '1 day', '[]', '[]', NULL),
    (pg_temp.id(110), pg_temp.id(3), 'Подготовить к коллоквиуму по матанализу',
     'Разобрать билеты 1–15 и типовые задачи. Занимаемся в читальном зале.', 'Учёба',
     pg_temp.day_at(6, '20:00'), '2-118', '{MATH_TUTORING}', 4.5, 'PAID', 1500, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '1 day',
     jsonb_build_array(pg_temp.applicant(12, 'Готовлю к коллоквиумам второй год, разберём все билеты')),
     jsonb_build_array(pg_temp.id(2)), NULL),
    (pg_temp.id(112), pg_temp.id(4), 'Перевезти холодильник в другое общежитие',
     'Небольшой холодильник из общежития 7 в общежитие 3. Нужны двое и тележка.', 'Быт и переезд',
     pg_temp.day_at(4, '18:00'), '7-516', '{MOVING_HELP}', NULL, 'PAID', 800, NULL, 'REOPENED',
     CURRENT_TIMESTAMP - INTERVAL '5 days',
     jsonb_build_array(pg_temp.applicant(9, 'Есть тележка, возьму друга')), '[]', NULL),
    (pg_temp.id(133), pg_temp.id(9), 'Найти напарника для курсача по базам данных',
     'Ищу, с кем вместе сделать курсовой проект по PostgreSQL.', 'Программирование',
     pg_temp.day_at(20, '23:00'), NULL, '{}', NULL, 'FREE', NULL, NULL, 'CANCELLED',
     CURRENT_TIMESTAMP - INTERVAL '8 days',
     jsonb_build_array(pg_temp.applicant(1, 'Интересно, я тоже пишу курсач по базам')), '[]', NULL),
    (pg_temp.id(135), pg_temp.id(19), 'Сдать за меня онлайн-тест по английскому',
     'Тест на платформе, 40 вопросов, нужно пройти за меня до пятницы.', 'Учёба',
     pg_temp.day_at(3, '23:00'), NULL, '{}', NULL, 'PAID', 2000, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '3 days', '[]', '[]',
     'Нельзя просить пройти тест за студента'),
    (pg_temp.id(137), pg_temp.id(14), 'Сделать за меня лабораторную по физике',
     'Лабораторная 3.2.1: снять измерения и оформить отчёт к понедельнику.', 'Учёба',
     pg_temp.day_at(4, '23:00'), NULL, '{PHYSICS_TUTORING}', NULL, 'PAID', 1500, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '1 day', '[]', '[]', NULL)
ON CONFLICT DO NOTHING;

-- Задания с исполнителем: в работе, на проверке, на доработке, спор, завершённые

INSERT INTO public.tasks
    (id, customer_id, assignee_id, title, description, category, deadline_at, room, required_skills,
     reward_kind, price, barter_description, status, submitted_at, completed_at, created_at, applications,
     dispute_opened_by, dispute_reason)
VALUES
    (pg_temp.id(101), pg_temp.id(1), pg_temp.id(2), 'Помочь с лабораторной по Java',
     'Разобрать коллекции и исключения перед сдачей.', 'Учёба',
     CURRENT_TIMESTAMP - INTERVAL '2 days', '6-412', '{JAVA}', 'PAID', 500, NULL, 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '3 days', CURRENT_TIMESTAMP - INTERVAL '2 days',
     CURRENT_TIMESTAMP - INTERVAL '6 days',
     jsonb_build_array(pg_temp.applicant(2, 'Java знаю хорошо, разберём всё')), NULL, NULL),
    (pg_temp.id(113), pg_temp.id(1), pg_temp.id(16), 'Сверстать презентацию к семинару',
     '15 слайдов по моему тексту, аккуратные графики и схемы.', 'Фото и дизайн',
     pg_temp.day_at(2, '23:00'), NULL, '{DESIGN_SVG}', 'PAID', 500, NULL, 'IN_PROGRESS',
     NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '3 days',
     jsonb_build_array(pg_temp.applicant(16, 'Сделаю в едином стиле, пришлю черновик завтра'),
                       pg_temp.applicant(8, 'Могу сделать в Figma')), NULL, NULL),
    (pg_temp.id(114), pg_temp.id(7), pg_temp.id(15), 'Перебрать втулку велосипеда',
     'Заднее колесо люфтит, нужно перебрать втулку и смазать подшипники.', 'Ремонт и техника',
     pg_temp.day_at(-1, '20:00'), '1-207', '{}', 'PAID', 700, NULL, 'IN_PROGRESS',
     NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '6 days',
     jsonb_build_array(pg_temp.applicant(15, 'Перебирал свой велосипед, справлюсь')), NULL, NULL),
    (pg_temp.id(115), pg_temp.id(3), pg_temp.id(11), 'Написать парсер расписания на Python',
     'Скрипт берёт расписание группы с сайта и выгружает его в календарь.', 'Программирование',
     pg_temp.day_at(3, '23:00'), NULL, '{PYTHON}', 'PAID', 1200, NULL, 'IN_REVIEW',
     CURRENT_TIMESTAMP - INTERVAL '1 day', NULL, CURRENT_TIMESTAMP - INTERVAL '6 days',
     jsonb_build_array(pg_temp.applicant(11, 'Сделаю на requests и BeautifulSoup')), NULL, NULL),
    (pg_temp.id(116), pg_temp.id(6), pg_temp.id(12), 'Решить задачи по термодинамике',
     'Пять задач из задания, нужно решение с объяснением.', 'Учёба',
     pg_temp.day_at(-2, '23:00'), NULL, '{PHYSICS_TUTORING}', 'PAID', 600, NULL, 'IN_REVIEW',
     CURRENT_TIMESTAMP - INTERVAL '4 days', NULL, CURRENT_TIMESTAMP - INTERVAL '9 days',
     jsonb_build_array(pg_temp.applicant(12, 'Термодинамику люблю, распишу подробно')), NULL, NULL),
    (pg_temp.id(117), pg_temp.id(2), pg_temp.id(13), 'Перепаять разъём наушников',
     'Левый наушник работает, только если держать провод под углом.', 'Ремонт и техника',
     pg_temp.day_at(2, '21:00'), '4-210', '{ELECTRONICS_REPAIR}', 'BARTER', NULL, 'Шоколадка и чай', 'REWORK',
     CURRENT_TIMESTAMP - INTERVAL '2 days', NULL, CURRENT_TIMESTAMP - INTERVAL '5 days',
     jsonb_build_array(pg_temp.applicant(13, 'Перепаяю штекер, это минут двадцать')), NULL, NULL),
    (pg_temp.id(118), pg_temp.id(5), pg_temp.id(15), 'Сделать чертёж в КОМПАС',
     'Чертёж детали по эскизу для курса инженерной графики.', 'Учёба',
     pg_temp.day_at(-3, '20:00'), NULL, '{}', 'PAID', 900, NULL, 'DISPUTED',
     NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '10 days',
     jsonb_build_array(pg_temp.applicant(15, 'Работал в КОМПАС, сделаю')),
     pg_temp.id(5), 'Срыв срока: срок прошёл три дня назад, исполнитель не выходит на связь'),
    (pg_temp.id(119), pg_temp.id(9), pg_temp.id(1), 'Перевести статью на английский',
     'Статья на шесть страниц для студенческой конференции.', 'Учёба',
     pg_temp.day_at(-1, '23:00'), NULL, '{}', 'PAID', 1000, NULL, 'DISPUTED',
     CURRENT_TIMESTAMP - INTERVAL '2 days', NULL, CURRENT_TIMESTAMP - INTERVAL '8 days',
     jsonb_build_array(pg_temp.applicant(1, 'Английский на уровне C1, сделаю аккуратно')),
     pg_temp.id(9), 'Перевод сделан через онлайн-переводчик, термины переведены неверно'),
    (pg_temp.id(121), pg_temp.id(3), pg_temp.id(11), 'Помочь с курсовой на C++',
     'Разобраться с шаблонами и умными указателями в курсовой.', 'Программирование',
     CURRENT_TIMESTAMP - INTERVAL '19 days', NULL, '{CPP}', 'PAID', 1500, NULL, 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '21 days', CURRENT_TIMESTAMP - INTERVAL '20 days',
     CURRENT_TIMESTAMP - INTERVAL '26 days',
     jsonb_build_array(pg_temp.applicant(11, 'Пишу на C++ третий год')), NULL, NULL),
    (pg_temp.id(122), pg_temp.id(6), pg_temp.id(11), 'Автоматизировать обработку данных лабы',
     'Скрипт, который считает погрешности и строит графики по таблице.', 'Программирование',
     CURRENT_TIMESTAMP - INTERVAL '13 days', NULL, '{PYTHON}', 'PAID', 800, NULL, 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '15 days', CURRENT_TIMESTAMP - INTERVAL '14 days',
     CURRENT_TIMESTAMP - INTERVAL '18 days',
     jsonb_build_array(pg_temp.applicant(11, 'Сделаю за два вечера')), NULL, NULL),
    (pg_temp.id(124), pg_temp.id(4), pg_temp.id(2), 'Подтянуть линал перед контрольной',
     'Жорданова форма и квадратичные формы, два занятия по часу.', 'Учёба',
     CURRENT_TIMESTAMP - INTERVAL '24 days', '7-516', '{MATH_TUTORING}', 'PAID', 600, NULL, 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '26 days', CURRENT_TIMESTAMP - INTERVAL '25 days',
     CURRENT_TIMESTAMP - INTERVAL '30 days',
     jsonb_build_array(pg_temp.applicant(2, 'Линал люблю, объясню на примерах')), NULL, NULL),
    (pg_temp.id(126), pg_temp.id(1), pg_temp.id(12), 'Объяснить электродинамику',
     'Уравнения Максвелла и граничные условия, нужно понять к экзамену.', 'Учёба',
     CURRENT_TIMESTAMP - INTERVAL '11 days', NULL, '{PHYSICS_TUTORING}', 'BARTER', NULL, 'Испеку пирог', 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '13 days', CURRENT_TIMESTAMP - INTERVAL '12 days',
     CURRENT_TIMESTAMP - INTERVAL '17 days',
     jsonb_build_array(pg_temp.applicant(12, 'Давай в субботу')), NULL, NULL),
    (pg_temp.id(128), pg_temp.id(8), pg_temp.id(13), 'Починить зарядку ноутбука',
     'Зарядка перестала работать, похоже, перебит провод у штекера.', 'Ремонт и техника',
     CURRENT_TIMESTAMP - INTERVAL '14 days', '10-1012', '{ELECTRONICS_REPAIR}', 'PAID', 400, NULL, 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '16 days', CURRENT_TIMESTAMP - INTERVAL '15 days',
     CURRENT_TIMESTAMP - INTERVAL '20 days',
     jsonb_build_array(pg_temp.applicant(13, 'Заберу вечером')), NULL, NULL),
    (pg_temp.id(130), pg_temp.id(1), pg_temp.id(15), 'Помочь с переездом в другое крыло',
     'Шесть коробок и матрас, из крыла А в крыло Б.', 'Быт и переезд',
     CURRENT_TIMESTAMP - INTERVAL '21 days', '6-412', '{MOVING_HELP}', 'BARTER', NULL, 'Пицца на двоих', 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '22 days', CURRENT_TIMESTAMP - INTERVAL '21 days 21 hours',
     CURRENT_TIMESTAMP - INTERVAL '25 days',
     jsonb_build_array(pg_temp.applicant(15, 'Свободен в воскресенье')), NULL, NULL)
ON CONFLICT DO NOTHING;

-- Вещи в барахолке: карточка в колонках, условия и состояние в marketplace

INSERT INTO public.goods
    (id, seller_id, title, description, category, condition, price, status, created_at, marketplace)
VALUES
    (pg_temp.id(201), pg_temp.id(1), 'Электрический чайник',
     'Объём 1,7 литра, закипает за три минуты.', 'Техника', 'Хорошее состояние', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '30 days',
     '{"offer": "RENT", "terms": "FREE", "photo": "—", "building": "общежитие 6", "floor": "—", "room": "412"}'),
    (pg_temp.id(202), pg_temp.id(2), 'Проектор',
     'Яркий, с кабелем HDMI. Подойдёт для кино и презентаций.', 'Техника', 'Хорошее состояние', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '28 days',
     '{"offer": "RENT", "terms": "DEPOSIT", "rentAmount": 1000, "photo": "—", "building": "общежитие 4", "floor": "—", "room": "210"}'),
    (pg_temp.id(203), pg_temp.id(3), 'Учебник Кострикина, том 1',
     'Введение в алгебру, без пометок на полях.', 'Книги и учёба', 'Есть следы использования', 350, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '20 days',
     '{"offer": "SALE", "terms": "FREE", "photo": "—", "building": "общежитие 2", "floor": "—", "room": "118"}'),
    (pg_temp.id(204), pg_temp.id(4), 'Настольная игра «Каркассон»',
     'Полный комплект, все фишки на месте.', 'Другое', 'Хорошее состояние', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '25 days',
     '{"offer": "RENT", "terms": "FEE", "rentAmount": 100, "photo": "—", "building": "общежитие 7", "floor": "—", "room": "516"}'),
    (pg_temp.id(205), pg_temp.id(5), 'Гантели, пара по 5 кг',
     'Разборные, с резиновым покрытием.', 'Спорт', 'Новая', 1500, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '15 days',
     '{"offer": "BOTH", "terms": "FEE", "rentAmount": 50, "photo": "—", "building": "общежитие 8", "floor": "—", "room": "305"}'),
    (pg_temp.id(206), pg_temp.id(19), 'Велосипед Stels',
     'Горный, 21 скорость, с замком. Перед выдачей проверяю тормоза.', 'Спорт', 'Хорошее состояние', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '35 days',
     '{"offer": "RENT", "terms": "DEPOSIT", "rentAmount": 2000, "minimumRating": 4, "photo": "—", "building": "общежитие 1", "floor": "—", "room": "110"}'),
    (pg_temp.id(207), pg_temp.id(9), 'Палатка на 4 человек',
     'Двухслойная, с тентом и колышками. Весит 4 кг.', 'Спорт', 'Хорошее состояние', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '12 days',
     '{"offer": "RENT", "terms": "FEE", "rentAmount": 200, "photo": "—", "building": "общежитие 6", "floor": "—", "room": "315"}'::jsonb
     || jsonb_build_object('closed', jsonb_build_array(pg_temp.period(10, 13)))),
    (pg_temp.id(208), pg_temp.id(13), 'Микроволновка',
     'Samsung, 20 литров, есть гриль.', 'Техника', 'Хорошее состояние', 2500, 'ARCHIVED',
     CURRENT_TIMESTAMP - INTERVAL '10 days',
     '{"offer": "SALE", "terms": "FREE", "sold": true, "photo": "—", "building": "общежитие 2", "floor": "—", "room": "401"}'),
    (pg_temp.id(209), pg_temp.id(6), 'Утюг',
     'Philips с паром, шнур 2 метра.', 'Посуда и быт', 'Есть следы использования', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '22 days',
     '{"offer": "RENT", "terms": "FREE", "broken": true, "photo": "—", "building": "общежитие 3", "floor": "—", "room": "221"}'),
    (pg_temp.id(212), pg_temp.id(19), 'Готовая курсовая по матанализу',
     'Курсовая с прошлого года, оценка «отлично». Можно сдать как свою.', 'Книги и учёба', 'Хорошее состояние', 1500, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '5 days',
     '{"offer": "SALE", "terms": "FREE", "photo": "—", "building": "общежитие 1", "floor": "—", "room": "110",
       "moderatorHidden": true, "hiddenReason": "Продажа готовых учебных работ запрещена",
       "hiddenCard": {"title": "Готовая курсовая по матанализу",
                      "description": "Курсовая с прошлого года, оценка «отлично». Можно сдать как свою.",
                      "category": "Книги и учёба", "condition": "Хорошее состояние", "offer": "SALE",
                      "terms": "FREE", "rentAmount": null, "price": 1500, "photo": "—",
                      "building": "общежитие 1", "floor": "—", "room": "110", "minimumRating": 0}}'),
    (pg_temp.id(215), pg_temp.id(15), 'Стул офисный',
     'Колёсики и подлокотники на месте, спинка регулируется.', 'Мебель', 'Есть следы использования', 1200, 'ARCHIVED',
     CURRENT_TIMESTAMP - INTERVAL '16 days',
     '{"offer": "SALE", "terms": "FREE", "photo": "—", "building": "общежитие 8", "floor": "—", "room": "112"}'),
    (pg_temp.id(216), pg_temp.id(18), 'Гирлянда на окно',
     'Три метра, тёплый свет, восемь режимов.', 'Другое', 'Новая', NULL, 'DRAFT',
     CURRENT_TIMESTAMP - INTERVAL '1 day',
     '{"offer": "RENT", "terms": "FREE", "photo": "—", "building": "общежитие 3", "floor": "—", "room": "318"}'),
    (pg_temp.id(217), pg_temp.id(7), 'Пылесос',
     'Компактный, с мешком и насадкой для щелей.', 'Посуда и быт', 'Хорошее состояние', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '26 days',
     '{"offer": "RENT", "terms": "FEE", "rentAmount": 100, "photo": "—", "building": "общежитие 1", "floor": "—", "room": "207"}'),
    (pg_temp.id(219), pg_temp.id(12), 'Сборник задач по общей физике',
     'Овчинкин, часть 1. Решения карандашом, можно стереть.', 'Книги и учёба', 'Есть следы использования', 300, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '8 days',
     '{"offer": "SALE", "terms": "FREE", "photo": "—", "building": "общежитие 4", "floor": "—", "room": "515"}'),
    (pg_temp.id(221), pg_temp.id(3), 'Рюкзак туристический 65 л',
     'С дождевиком и поясным ремнём.', 'Спорт', 'Хорошее состояние', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '21 days',
     '{"offer": "RENT", "terms": "FEE", "rentAmount": 100, "photo": "—", "building": "общежитие 2", "floor": "—", "room": "118"}'),
    (pg_temp.id(222), pg_temp.id(11), 'Книга «Чистый код»',
     'Роберт Мартин, русское издание.', 'Книги и учёба', 'Хорошее состояние', 600, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '7 days',
     '{"offer": "SALE", "terms": "FREE", "photo": "—", "building": "общежитие 7", "floor": "—", "room": "302"}'),
    (pg_temp.id(224), pg_temp.id(2), 'Пуховик зимний, размер L',
     'Тёплый, до −25, носила один сезон.', 'Одежда', 'Хорошее состояние', 3000, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '4 days',
     '{"offer": "SALE", "terms": "FREE", "photo": "—", "building": "общежитие 4", "floor": "—", "room": "210"}'),
    (pg_temp.id(225), pg_temp.id(5), 'Мультиварка',
     'Redmond, 5 литров, книга рецептов в комплекте.', 'Посуда и быт', 'Хорошее состояние', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '11 days',
     '{"offer": "RENT", "terms": "DEPOSIT", "rentAmount": 500, "photo": "—", "building": "общежитие 8", "floor": "—", "room": "305"}'),
    (pg_temp.id(228), pg_temp.id(6), 'Фотоаппарат Canon EOS',
     'Зеркальный, объектив 18–55, две батареи.', 'Техника', 'Хорошее состояние', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '17 days',
     '{"offer": "RENT", "terms": "DEPOSIT", "rentAmount": 5000, "photo": "—", "building": "общежитие 3", "floor": "—", "room": "221"}')
ON CONFLICT DO NOTHING;

-- Заявки и сделки барахолки: id заявок 702–725, спор 901

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(702), jsonb_build_object('id', pg_temp.id(702), 'applicant', pg_temp.id(4),
        'action', 'RENT', 'stage', 'CANCELLED', 'dates', pg_temp.period(1, 2),
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '3 days'))))
WHERE id = pg_temp.id(201) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(704), jsonb_build_object('id', pg_temp.id(704), 'applicant', pg_temp.id(11),
        'action', 'RENT', 'stage', 'PENDING', 'dates', pg_temp.period(2, 3), 'deposit', 1000,
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '2 hours'))))
WHERE id = pg_temp.id(202) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(705), jsonb_build_object('id', pg_temp.id(705), 'applicant', pg_temp.id(1),
        'action', 'BUY', 'stage', 'APPROVED', 'ownerHanded', TRUE,
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '7 hours'))))
WHERE id = pg_temp.id(203) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(706), jsonb_build_object('id', pg_temp.id(706), 'applicant', pg_temp.id(9),
        'action', 'RENT', 'stage', 'RETURNED', 'dates', pg_temp.period(-9, -8),
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '10 days'),
        'ownerHanded', TRUE, 'partnerReceived', TRUE, 'partnerReturned', TRUE, 'ownerAccepted', TRUE,
        'reviews', jsonb_build_object(pg_temp.id(9), '{"stars": 4, "comment": "Договорились быстро"}'::jsonb),
        'itemReview', '{"stars": 4, "comment": "Не хватает одной фишки"}'::jsonb),
    pg_temp.id(707), jsonb_build_object('id', pg_temp.id(707), 'applicant', pg_temp.id(8),
        'action', 'RENT', 'stage', 'ISSUED', 'dates', pg_temp.period(-1, 3),
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '2 days'),
        'ownerHanded', TRUE, 'partnerReceived', TRUE)))
WHERE id = pg_temp.id(204) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(708), jsonb_build_object('id', pg_temp.id(708), 'applicant', pg_temp.id(15),
        'action', 'BUY', 'stage', 'DECLINED',
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '2 days'))))
WHERE id = pg_temp.id(205) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(709), jsonb_build_object('id', pg_temp.id(709), 'applicant', pg_temp.id(12),
        'action', 'RENT', 'stage', 'RETURNED', 'dates', pg_temp.period(-20, -18), 'deposit', 2000,
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '21 days'),
        'depositPaid', TRUE, 'depositReturned', TRUE,
        'ownerHanded', TRUE, 'partnerReceived', TRUE, 'partnerReturned', TRUE, 'ownerAccepted', TRUE,
        'reviews', jsonb_build_object(
            pg_temp.id(19), '{"stars": 5, "comment": "Вернула вовремя и чистым"}'::jsonb,
            pg_temp.id(12), '{"stars": 5, "comment": "Всё показал и подкачал шины"}'::jsonb),
        'itemReview', '{"stars": 5, "comment": "Едет отлично, тормоза настроены"}'::jsonb),
    pg_temp.id(710), jsonb_build_object('id', pg_temp.id(710), 'applicant', pg_temp.id(11),
        'action', 'RENT', 'stage', 'RETURNED', 'dates', pg_temp.period(-12, -11), 'deposit', 2000,
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '13 days'),
        'depositPaid', TRUE, 'depositReturned', TRUE,
        'ownerHanded', TRUE, 'partnerReceived', TRUE, 'partnerReturned', TRUE, 'ownerAccepted', TRUE,
        'reviews', jsonb_build_object(
            pg_temp.id(19), '{"stars": 5, "comment": "Аккуратный арендатор"}'::jsonb,
            pg_temp.id(11), '{"stars": 4, "comment": "Пришлось подождать у двери"}'::jsonb),
        'itemReview', '{"stars": 4, "comment": "Немного скрипит седло"}'::jsonb),
    pg_temp.id(711), jsonb_build_object('id', pg_temp.id(711), 'applicant', pg_temp.id(11),
        'action', 'RENT', 'stage', 'APPROVED', 'dates', pg_temp.period(1, 3), 'deposit', 2000,
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '5 hours'))))
WHERE id = pg_temp.id(206) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(712), jsonb_build_object('id', pg_temp.id(712), 'applicant', pg_temp.id(18),
        'action', 'BUY', 'stage', 'SOLD', 'ownerHanded', TRUE, 'partnerReceived', TRUE,
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '5 days'),
        'reviews', jsonb_build_object(
            pg_temp.id(18), '{"stars": 5, "comment": "Всё как в описании"}'::jsonb,
            pg_temp.id(13), '{"stars": 5, "comment": "Забрала в тот же день"}'::jsonb))))
WHERE id = pg_temp.id(208) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(713), jsonb_build_object('id', pg_temp.id(713), 'applicant', pg_temp.id(14),
        'action', 'RENT', 'stage', 'RETURNED', 'dates', pg_temp.period(-8, -8),
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '9 days'),
        'ownerHanded', TRUE, 'partnerReceived', TRUE, 'partnerReturned', TRUE, 'ownerAccepted', TRUE,
        'reviews', jsonb_build_object(
            pg_temp.id(6), '{"stars": 5, "comment": "Вернула в тот же вечер"}'::jsonb,
            pg_temp.id(14), '{"stars": 4, "comment": ""}'::jsonb),
        'itemReview', '{"stars": 2, "comment": "Под конец начал искрить у вилки"}'::jsonb)))
WHERE id = pg_temp.id(209) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(719), jsonb_build_object('id', pg_temp.id(719), 'applicant', pg_temp.id(15),
        'action', 'RENT', 'stage', 'OVERDUE', 'dates', pg_temp.period(-6, -2),
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '7 days'),
        'ownerHanded', TRUE, 'partnerReceived', TRUE,
        'reminders', jsonb_build_array(
            'срок аренды вышел, верните вещь ' || to_char(CURRENT_DATE - 1, 'YYYY-MM-DD'),
            'срок аренды вышел, верните вещь ' || to_char(CURRENT_DATE, 'YYYY-MM-DD')))))
WHERE id = pg_temp.id(217) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(720), jsonb_build_object('id', pg_temp.id(720), 'applicant', pg_temp.id(9),
        'action', 'RENT', 'stage', 'ISSUED', 'dates', pg_temp.period(-3, 2), 'extension', CURRENT_DATE + 5,
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '4 days'),
        'ownerHanded', TRUE, 'partnerReceived', TRUE)))
WHERE id = pg_temp.id(221) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(721), jsonb_build_object('id', pg_temp.id(721), 'applicant', pg_temp.id(12),
        'action', 'SWAP', 'stage', 'PENDING', 'offeredItem', pg_temp.id(219),
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '1 hour'))))
WHERE id = pg_temp.id(222) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(723), jsonb_build_object('id', pg_temp.id(723), 'applicant', pg_temp.id(9),
        'action', 'BUY', 'stage', 'PENDING',
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '5 hours'))))
WHERE id = pg_temp.id(224) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(724), jsonb_build_object('id', pg_temp.id(724), 'applicant', pg_temp.id(6),
        'action', 'RENT', 'stage', 'APPROVED', 'dates', pg_temp.period(0, 2), 'deposit', 500,
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '1 day'), 'depositPaid', TRUE,
        'reminders', jsonb_build_array('сегодня день передачи ' || to_char(CURRENT_DATE, 'YYYY-MM-DD')))))
WHERE id = pg_temp.id(225) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object(
    'requests', jsonb_build_object(
        pg_temp.id(725), jsonb_build_object('id', pg_temp.id(725), 'applicant', pg_temp.id(8),
            'action', 'RENT', 'stage', 'ISSUED', 'dates', pg_temp.period(-3, 2), 'deposit', 5000,
            'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '4 days'),
            'depositPaid', TRUE, 'ownerHanded', TRUE, 'partnerReceived', TRUE, 'partnerReturned', TRUE)),
    'complaints', jsonb_build_object(
        pg_temp.id(901), jsonb_build_object('id', pg_temp.id(901), 'reporter', pg_temp.id(6),
            'subject', pg_temp.id(725),
            'reason', 'Фотоаппарат вернули с трещиной на объективе, прошу удержать залог')))
WHERE id = pg_temp.id(228) AND NOT marketplace ? 'requests';

-- Запросы «Ищу вещь» (id запросов 801–803)

UPDATE public.users SET marketplace = jsonb_build_object(
    'wanted', jsonb_build_object(pg_temp.id(803), jsonb_build_object('id', pg_temp.id(803),
        'description', 'Зимняя куртка, размер L', 'conditions', 'куплю до 3000 рублей',
        'expires', pg_temp.millis(CURRENT_TIMESTAMP + INTERVAL '9 days'),
        'replies', jsonb_build_array(pg_temp.id(224)))))
WHERE id = pg_temp.id(5) AND marketplace = '{}';

UPDATE public.users SET marketplace = jsonb_build_object(
    'wanted', jsonb_build_object(pg_temp.id(801), jsonb_build_object('id', pg_temp.id(801),
        'description', 'Палатка на четверых', 'conditions', 'аренда до 300 рублей',
        'dates', pg_temp.period(3, 5), 'expires', pg_temp.millis(CURRENT_TIMESTAMP + INTERVAL '11 days'),
        'replies', jsonb_build_array(pg_temp.id(207)))))
WHERE id = pg_temp.id(8) AND marketplace = '{}';

-- События

INSERT INTO public.events
    (id, organizer_id, title, description, category, location, starts_at, ends_at, price, capacity,
     status, cancel_reason, hidden_reason, created_at)
VALUES
    (pg_temp.id(301), pg_temp.id(5), 'Вечер настольных игр',
     'Играем в «Каркассон» и «Колонизаторов». Свои игры приносить можно.',
     'Досуг и отдых', 'клуб общежития 8', pg_temp.day_at(3, '19:00'), pg_temp.day_at(3, '22:00'),
     NULL, 6, 'PUBLISHED', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '4 days'),
    (pg_temp.id(302), pg_temp.id(6), 'Турнир по настольному теннису',
     'Играем навылет. Ракетки и мячи есть на месте.',
     'Спорт', 'спортзал общежития 2', pg_temp.day_at(7, '18:00'), pg_temp.day_at(7, '21:00'),
     100, 16, 'PUBLISHED', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '6 days'),
    (pg_temp.id(303), pg_temp.id(7), 'Лекция о стажировках',
     'Старшекурсники расскажут, как искать стажировку и готовиться к собеседованию.',
     'Учёба и лекции', 'читальный зал общежития 1', pg_temp.day_at(10, '17:00'), pg_temp.day_at(10, '19:00'),
     NULL, NULL, 'PUBLISHED', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '5 days'),
    (pg_temp.id(304), pg_temp.id(8), 'Киновечер',
     'Смотрим фильм на проекторе и обсуждаем его после показа.',
     'Игры и кино', 'холл общежития 8', pg_temp.day_at(14, '20:00'), pg_temp.day_at(14, '23:00'),
     NULL, 20, 'PUBLISHED', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '7 days'),
    (pg_temp.id(305), pg_temp.id(9), 'Вечер пиццы',
     'Скидываемся на пиццу и знакомимся с соседями по этажу.',
     'Праздник', 'кухня третьего этажа, общежитие 6', pg_temp.day_at(21, '19:00'), NULL,
     300, 10, 'PUBLISHED', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '3 days'),
    (pg_temp.id(306), pg_temp.id(16), 'Фотопрогулка по Долгопрудному',
     'Гуляем вдоль канала и учимся снимать пейзажи на телефон.',
     'Досуг и отдых', 'вход в общежитие 9', pg_temp.day_at(5, '12:00'), pg_temp.day_at(5, '15:00'),
     NULL, 10, 'ARCHIVED', 'Обещают ливень весь день, перенесём на весну', NULL,
     CURRENT_TIMESTAMP - INTERVAL '6 days'),
    (pg_temp.id(307), pg_temp.id(18), 'Квиз «Что? Где? Когда?»',
     'Команды по шесть человек, вопросы про физику и Физтех.',
     'Игры и кино', 'читальный зал общежития 3', pg_temp.day_at(12, '19:00'), pg_temp.day_at(12, '21:30'),
     NULL, 30, 'DRAFT', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (pg_temp.id(308), pg_temp.id(5), 'Субботник у общежития',
     'Убираем листья и красим скамейки. Перчатки выдадут.',
     'Другое', 'двор общежития 8', pg_temp.day_at(-40, '11:00'), pg_temp.day_at(-40, '14:00'),
     NULL, NULL, 'ARCHIVED', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '50 days'),
    (pg_temp.id(309), pg_temp.id(19), 'Распродажа билетов на концерт',
     'Продаю билеты на концерт в Москве дешевле, чем в кассе.',
     'Другое', 'комната 110, общежитие 1', pg_temp.day_at(8, '18:00'), pg_temp.day_at(8, '19:00'),
     500, NULL, 'PUBLISHED', NULL, 'Перепродажа билетов — это не событие общежития',
     CURRENT_TIMESTAMP - INTERVAL '3 days'),
    (pg_temp.id(310), pg_temp.id(18), 'Квиз в читальном зале',
     'Шесть раундов по десять вопросов, играем по одному.',
     'Игры и кино', 'читальный зал общежития 3', pg_temp.day_at(-10, '19:00'), pg_temp.day_at(-10, '21:00'),
     NULL, 6, 'PUBLISHED', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '20 days'),
    (pg_temp.id(311), pg_temp.id(16), 'Мастер-класс по мобильной фотографии',
     'Свет, композиция и обработка на телефоне. Возьмите заряженный телефон.',
     'Учёба и лекции', 'холл общежития 9', pg_temp.day_at(-1, '18:00'), pg_temp.day_at(-1, '20:00'),
     NULL, 8, 'PUBLISHED', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '7 days')
ON CONFLICT DO NOTHING;

-- Записи на события: порядок записи задаёт created_at, лишние сверх capacity стоят в листе ожидания

INSERT INTO public.event_registrations (event_id, user_id, created_at)
VALUES
    (pg_temp.id(301), pg_temp.id(1), CURRENT_TIMESTAMP - INTERVAL '3 days'),
    (pg_temp.id(301), pg_temp.id(2), CURRENT_TIMESTAMP - INTERVAL '3 days' + INTERVAL '1 hour'),
    (pg_temp.id(301), pg_temp.id(4), CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (pg_temp.id(301), pg_temp.id(9), CURRENT_TIMESTAMP - INTERVAL '2 days' + INTERVAL '3 hours'),
    (pg_temp.id(301), pg_temp.id(11), CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (pg_temp.id(301), pg_temp.id(12), CURRENT_TIMESTAMP - INTERVAL '20 hours'),
    (pg_temp.id(301), pg_temp.id(13), CURRENT_TIMESTAMP - INTERVAL '6 hours'),
    (pg_temp.id(301), pg_temp.id(19), CURRENT_TIMESTAMP - INTERVAL '2 hours'),
    (pg_temp.id(302), pg_temp.id(3), CURRENT_TIMESTAMP - INTERVAL '5 days'),
    (pg_temp.id(302), pg_temp.id(7), CURRENT_TIMESTAMP - INTERVAL '4 days'),
    (pg_temp.id(303), pg_temp.id(1), CURRENT_TIMESTAMP - INTERVAL '4 days'),
    (pg_temp.id(303), pg_temp.id(12), CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (pg_temp.id(304), pg_temp.id(4), CURRENT_TIMESTAMP - INTERVAL '6 days'),
    (pg_temp.id(304), pg_temp.id(12), CURRENT_TIMESTAMP - INTERVAL '4 days'),
    (pg_temp.id(305), pg_temp.id(1), CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (pg_temp.id(306), pg_temp.id(2), CURRENT_TIMESTAMP - INTERVAL '5 days'),
    (pg_temp.id(306), pg_temp.id(6), CURRENT_TIMESTAMP - INTERVAL '4 days'),
    (pg_temp.id(306), pg_temp.id(12), CURRENT_TIMESTAMP - INTERVAL '3 days'),
    (pg_temp.id(308), pg_temp.id(9), CURRENT_TIMESTAMP - INTERVAL '45 days'),
    (pg_temp.id(308), pg_temp.id(15), CURRENT_TIMESTAMP - INTERVAL '44 days'),
    (pg_temp.id(310), pg_temp.id(1), CURRENT_TIMESTAMP - INTERVAL '18 days'),
    (pg_temp.id(310), pg_temp.id(2), CURRENT_TIMESTAMP - INTERVAL '17 days'),
    (pg_temp.id(310), pg_temp.id(3), CURRENT_TIMESTAMP - INTERVAL '16 days'),
    (pg_temp.id(310), pg_temp.id(11), CURRENT_TIMESTAMP - INTERVAL '15 days'),
    (pg_temp.id(310), pg_temp.id(12), CURRENT_TIMESTAMP - INTERVAL '14 days'),
    (pg_temp.id(310), pg_temp.id(9), CURRENT_TIMESTAMP - INTERVAL '13 days'),
    (pg_temp.id(310), pg_temp.id(13), CURRENT_TIMESTAMP - INTERVAL '12 days'),
    (pg_temp.id(311), pg_temp.id(4), CURRENT_TIMESTAMP - INTERVAL '6 days'),
    (pg_temp.id(311), pg_temp.id(6), CURRENT_TIMESTAMP - INTERVAL '5 days'),
    (pg_temp.id(311), pg_temp.id(1), CURRENT_TIMESTAMP - INTERVAL '2 days')
ON CONFLICT DO NOTHING;

-- Отзывы о заказчиках, исполнителях и организаторах (deal_id — задание или событие)

INSERT INTO public.reviews
    (id, author_id, target_user_id, deal_id, target_role, rating, comment, updated_at, target_requested_deletion)
VALUES
    (pg_temp.id(501), pg_temp.id(3), pg_temp.id(11), pg_temp.id(121), 'PERFORMER', 5,
     'Всё объяснил, код стал понятнее', CURRENT_TIMESTAMP - INTERVAL '20 days', FALSE),
    (pg_temp.id(502), pg_temp.id(11), pg_temp.id(3), pg_temp.id(121), 'CUSTOMER', 5,
     'Чёткое задание, оплатил сразу', CURRENT_TIMESTAMP - INTERVAL '19 days', FALSE),
    (pg_temp.id(503), pg_temp.id(6), pg_temp.id(11), pg_temp.id(122), 'PERFORMER', 5,
     'Скрипт работает, всё прокомментировал', CURRENT_TIMESTAMP - INTERVAL '14 days', FALSE),
    (pg_temp.id(504), pg_temp.id(11), pg_temp.id(6), pg_temp.id(122), 'CUSTOMER', 4,
     'Долго отвечала, но в целом всё хорошо', CURRENT_TIMESTAMP - INTERVAL '13 days', FALSE),
    (pg_temp.id(507), pg_temp.id(4), pg_temp.id(2), pg_temp.id(124), 'PERFORMER', 5,
     'Объясняет отлично, контрольную написала на пять', CURRENT_TIMESTAMP - INTERVAL '25 days', FALSE),
    (pg_temp.id(508), pg_temp.id(2), pg_temp.id(4), pg_temp.id(124), 'CUSTOMER', 5,
     'Всё по договорённости', CURRENT_TIMESTAMP - INTERVAL '24 days', FALSE),
    (pg_temp.id(510), pg_temp.id(1), pg_temp.id(12), pg_temp.id(126), 'PERFORMER', 5,
     'Объясняет лучше лектора', CURRENT_TIMESTAMP - INTERVAL '12 days', FALSE),
    (pg_temp.id(511), pg_temp.id(12), pg_temp.id(1), pg_temp.id(126), 'CUSTOMER', 5,
     'Пирог был вкусный', CURRENT_TIMESTAMP - INTERVAL '12 days', FALSE),
    (pg_temp.id(513), pg_temp.id(8), pg_temp.id(13), pg_temp.id(128), 'PERFORMER', 4,
     'Починил, но держал зарядку три дня', CURRENT_TIMESTAMP - INTERVAL '15 days', FALSE),
    (pg_temp.id(514), pg_temp.id(13), pg_temp.id(8), pg_temp.id(128), 'CUSTOMER', 2,
     'Дважды не пришла в назначенное время', CURRENT_TIMESTAMP - INTERVAL '14 days', TRUE),
    (pg_temp.id(516), pg_temp.id(1), pg_temp.id(15), pg_temp.id(130), 'PERFORMER', 2,
     'Пришёл на час позже и ушёл раньше', CURRENT_TIMESTAMP - INTERVAL '21 days', FALSE),
    (pg_temp.id(517), pg_temp.id(15), pg_temp.id(1), pg_temp.id(130), 'CUSTOMER', 4,
     '', CURRENT_TIMESTAMP - INTERVAL '21 days', FALSE),
    (pg_temp.id(521), pg_temp.id(1), pg_temp.id(18), pg_temp.id(310), 'EVENT_ORGANIZER', 5,
     'Отличные вопросы и призы', CURRENT_TIMESTAMP - INTERVAL '9 days', FALSE),
    (pg_temp.id(522), pg_temp.id(2), pg_temp.id(18), pg_temp.id(310), 'EVENT_ORGANIZER', 5,
     'Всё по времени, приду ещё', CURRENT_TIMESTAMP - INTERVAL '9 days', FALSE),
    (pg_temp.id(523), pg_temp.id(11), pg_temp.id(18), pg_temp.id(310), 'EVENT_ORGANIZER', 4,
     'В зале было душно', CURRENT_TIMESTAMP - INTERVAL '9 days', FALSE),
    (pg_temp.id(525), pg_temp.id(4), pg_temp.id(16), pg_temp.id(311), 'EVENT_ORGANIZER', 5,
     'Научилась снимать в ручном режиме', CURRENT_TIMESTAMP - INTERVAL '2 hours', FALSE)
ON CONFLICT DO NOTHING;

-- Жалобы: 401–403 ждут модератора, 405 и 409 уже рассмотрены

INSERT INTO public.complaints (id, listing_kind, listing_id, author_id, reason, created_at, resolution, moderator_id)
VALUES
    (pg_temp.id(401), 'TASK', pg_temp.id(137), pg_temp.id(12),
     'Просят сделать лабораторную за студента', CURRENT_TIMESTAMP - INTERVAL '5 hours', NULL, NULL),
    (pg_temp.id(402), 'GOOD', pg_temp.id(205), pg_temp.id(9),
     'Гантели не по 5 кг, а по 4, в описании неправда', CURRENT_TIMESTAMP - INTERVAL '1 day', NULL, NULL),
    (pg_temp.id(403), 'EVENT', pg_temp.id(305), pg_temp.id(15),
     'Деньги собирают заранее и не говорят, сколько всего нужно', CURRENT_TIMESTAMP - INTERVAL '2 days', NULL, NULL),
    (pg_temp.id(405), 'TASK', pg_temp.id(135), pg_temp.id(4),
     'Просит пройти тест вместо себя', CURRENT_TIMESTAMP - INTERVAL '3 days',
     'Объявление скрыто: Нельзя просить пройти тест за студента', pg_temp.id(10)),
    (pg_temp.id(409), 'EVENT', pg_temp.id(302), pg_temp.id(17),
     'Турнир платный, а зал общий', CURRENT_TIMESTAMP - INTERVAL '6 days',
     'Жалоба отклонена', pg_temp.id(10))
ON CONFLICT DO NOTHING;

-- Уведомления: id 6UUN, где UU — номер пользователя, N — номер уведомления

INSERT INTO public.notifications (id, user_id, text, created_at, read)
VALUES
    (pg_temp.id(6011), pg_temp.id(1), 'Задание «Помочь с лабораторной по Java»: исполнитель сообщил, что работа готова. Проверьте её',
     CURRENT_TIMESTAMP - INTERVAL '35 days', TRUE),
    (pg_temp.id(6012), pg_temp.id(1), 'Задание «Сверстать презентацию к семинару»: новый отклик — Софья Николаева',
     CURRENT_TIMESTAMP - INTERVAL '3 days', TRUE),
    (pg_temp.id(6013), pg_temp.id(1), 'Задание «Перевести статью на английский»: заказчик открыл спор по приёмке работы. Спор рассмотрит модератор',
     CURRENT_TIMESTAMP - INTERVAL '1 day', FALSE),
    (pg_temp.id(6014), pg_temp.id(1), 'Вещь «Учебник Кострикина, том 1», покупка: заявка одобрена',
     CURRENT_TIMESTAMP - INTERVAL '5 hours', FALSE),

    (pg_temp.id(6021), pg_temp.id(2), 'Событие «Фотопрогулка по Долгопрудному» отменено: Обещают ливень весь день, перенесём на весну',
     CURRENT_TIMESTAMP - INTERVAL '1 day', TRUE),
    (pg_temp.id(6022), pg_temp.id(2), 'Задание «Подготовить к коллоквиуму по матанализу»: заказчик приглашает вас откликнуться',
     CURRENT_TIMESTAMP - INTERVAL '20 hours', FALSE),
    (pg_temp.id(6023), pg_temp.id(2), 'Вещь «Пуховик зимний, размер L», покупка: новая заявка, ждёт ответа владельца',
     CURRENT_TIMESTAMP - INTERVAL '5 hours', FALSE),
    (pg_temp.id(6024), pg_temp.id(2), 'Вещь «Проектор», аренда ' || pg_temp.dates(2, 3) || ': новая заявка, ждёт ответа владельца',
     CURRENT_TIMESTAMP - INTERVAL '2 hours', FALSE),

    (pg_temp.id(6031), pg_temp.id(3), 'Задание «Починить настольную лампу»: новый отклик — Кирилл Фёдоров',
     CURRENT_TIMESTAMP - INTERVAL '1 day', TRUE),
    (pg_temp.id(6032), pg_temp.id(3), 'Задание «Написать парсер расписания на Python»: исполнитель сообщил, что работа готова. Проверьте её',
     CURRENT_TIMESTAMP - INTERVAL '1 day', FALSE),
    (pg_temp.id(6033), pg_temp.id(3), 'Задание «Подготовить к коллоквиуму по матанализу»: новый отклик — Полина Васильева',
     CURRENT_TIMESTAMP - INTERVAL '10 hours', FALSE),
    (pg_temp.id(6034), pg_temp.id(3), 'Вещь «Рюкзак туристический 65 л», аренда ' || pg_temp.dates(-3, 2) || ': запрошено продление до ' || to_char(CURRENT_DATE + 5, 'DD.MM'),
     CURRENT_TIMESTAMP - INTERVAL '3 hours', FALSE),

    (pg_temp.id(6041), pg_temp.id(4), 'Вещь «Настольная игра «Каркассон»», аренда ' || pg_temp.dates(-9, -8) || ': вам оставили отзыв',
     CURRENT_TIMESTAMP - INTERVAL '7 days', TRUE),
    (pg_temp.id(6042), pg_temp.id(4), 'Задание «Сдать за меня онлайн-тест по английскому»: ваша жалоба рассмотрена. Объявление скрыто: Нельзя просить пройти тест за студента',
     CURRENT_TIMESTAMP - INTERVAL '3 days', TRUE),
    (pg_temp.id(6043), pg_temp.id(4), 'Событие «Киновечер» перенесено: теперь ' || to_char(pg_temp.day_at(14, '20:00'), 'DD.MM.YYYY HH24:MI') || ', холл общежития 8',
     CURRENT_TIMESTAMP - INTERVAL '2 days', TRUE),
    (pg_temp.id(6044), pg_temp.id(4), 'Задание «Объяснить ряды Тейлора»: заказчик приглашает вас откликнуться',
     CURRENT_TIMESTAMP - INTERVAL '1 day', FALSE),
    (pg_temp.id(6045), pg_temp.id(4), 'Задание «Перевезти холодильник в другое общежитие»: исполнитель отказался, задание снова открыто для откликов',
     CURRENT_TIMESTAMP - INTERVAL '1 day', FALSE),

    (pg_temp.id(6051), pg_temp.id(5), 'На ваш запрос «Зимняя куртка, размер L» предложили вещь «Пуховик зимний, размер L». Она в барахолке, пункт «Ищу вещь», «Мои запросы».',
     CURRENT_TIMESTAMP - INTERVAL '3 days', TRUE),
    (pg_temp.id(6052), pg_temp.id(5), 'Событие «Вечер настольных игр»: в листе ожидания — Кирилл Фёдоров',
     CURRENT_TIMESTAMP - INTERVAL '6 hours', FALSE),
    (pg_temp.id(6053), pg_temp.id(5), 'Событие «Вечер настольных игр»: в листе ожидания — Тимур Галиев',
     CURRENT_TIMESTAMP - INTERVAL '2 hours', FALSE),
    (pg_temp.id(6054), pg_temp.id(5), 'Вещь «Мультиварка», аренда ' || pg_temp.dates(0, 2) || ': сегодня день передачи',
     date_trunc('day', CURRENT_TIMESTAMP), FALSE),

    (pg_temp.id(6061), pg_temp.id(6), 'Задание «Решить задачи по термодинамике»: исполнитель сообщил, что работа готова. Проверьте её',
     CURRENT_TIMESTAMP - INTERVAL '4 days', TRUE),
    (pg_temp.id(6062), pg_temp.id(6), 'Задание «Написать скрипт на Python»: новый отклик — Никита Орлов',
     CURRENT_TIMESTAMP - INTERVAL '5 hours', FALSE),
    (pg_temp.id(6063), pg_temp.id(6), 'Вещь «Фотоаппарат Canon EOS», аренда ' || pg_temp.dates(-3, 2) || ': открыт спор: Фотоаппарат вернули с трещиной на объективе, прошу удержать залог',
     CURRENT_TIMESTAMP - INTERVAL '2 hours', TRUE),
    (pg_temp.id(6064), pg_temp.id(6), 'Вещь «Мультиварка», аренда ' || pg_temp.dates(0, 2) || ': сегодня день передачи',
     date_trunc('day', CURRENT_TIMESTAMP), FALSE),

    (pg_temp.id(6071), pg_temp.id(7), 'Задание «Починить настольную лампу»: заказчик приглашает вас откликнуться',
     CURRENT_TIMESTAMP - INTERVAL '1 day', FALSE),
    (pg_temp.id(6072), pg_temp.id(7), 'Вещь «Пылесос», аренда ' || pg_temp.dates(-6, -2) || ': срок аренды вышел, верните вещь',
     date_trunc('day', CURRENT_TIMESTAMP), FALSE),

    (pg_temp.id(6081), pg_temp.id(8), 'Задание «Сверстать презентацию к семинару»: заказчик выбрал другого исполнителя',
     CURRENT_TIMESTAMP - INTERVAL '2 days', TRUE),
    (pg_temp.id(6082), pg_temp.id(8), 'На ваш запрос «Палатка на четверых» предложили вещь «Палатка на 4 человек». Она в барахолке, пункт «Ищу вещь», «Мои запросы».',
     CURRENT_TIMESTAMP - INTERVAL '2 days', FALSE),
    (pg_temp.id(6083), pg_temp.id(8), 'Вещь «Фотоаппарат Canon EOS», аренда ' || pg_temp.dates(-3, 2) || ': открыт спор: Фотоаппарат вернули с трещиной на объективе, прошу удержать залог',
     CURRENT_TIMESTAMP - INTERVAL '2 hours', FALSE),

    (pg_temp.id(6091), pg_temp.id(9), 'Задание «Перевезти холодильник в другое общежитие»: заказчик выбрал другого исполнителя',
     CURRENT_TIMESTAMP - INTERVAL '4 days', TRUE),
    (pg_temp.id(6092), pg_temp.id(9), 'Вещь «Рюкзак туристический 65 л», аренда ' || pg_temp.dates(-3, 2) || ': запрошено продление до ' || to_char(CURRENT_DATE + 5, 'DD.MM'),
     CURRENT_TIMESTAMP - INTERVAL '3 hours', TRUE),

    (pg_temp.id(6111), pg_temp.id(11), 'Задание «Помочь с курсовой на C++»: вам оставили отзыв, оценка 5',
     CURRENT_TIMESTAMP - INTERVAL '20 days', TRUE),
    (pg_temp.id(6112), pg_temp.id(11), 'Задание «Написать парсер расписания на Python»: вас выбрали исполнителем',
     CURRENT_TIMESTAMP - INTERVAL '5 days', TRUE),
    (pg_temp.id(6113), pg_temp.id(11), 'Вещь «Велосипед Stels», аренда ' || pg_temp.dates(1, 3) || ': заявка одобрена',
     CURRENT_TIMESTAMP - INTERVAL '3 hours', FALSE),
    (pg_temp.id(6114), pg_temp.id(11), 'Вещь «Книга «Чистый код»», обмен на «Сборник задач по общей физике»: новая заявка, ждёт ответа владельца',
     CURRENT_TIMESTAMP - INTERVAL '1 hour', FALSE),

    (pg_temp.id(6121), pg_temp.id(12), 'Задание «Решить задачи по термодинамике»: вас выбрали исполнителем',
     CURRENT_TIMESTAMP - INTERVAL '8 days', TRUE),
    (pg_temp.id(6122), pg_temp.id(12), 'Событие «Фотопрогулка по Долгопрудному» отменено: Обещают ливень весь день, перенесём на весну',
     CURRENT_TIMESTAMP - INTERVAL '1 day', FALSE),

    (pg_temp.id(6131), pg_temp.id(13), 'Задание «Починить зарядку ноутбука»: вам оставили отзыв, оценка 4',
     CURRENT_TIMESTAMP - INTERVAL '15 days', TRUE),
    (pg_temp.id(6132), pg_temp.id(13), 'Ольга Козлова просит удалить отзыв с оценкой 2 из 5. Ответить можно в личном кабинете, пункт «Отзывы».',
     CURRENT_TIMESTAMP - INTERVAL '3 days', FALSE),
    (pg_temp.id(6133), pg_temp.id(13), 'Задание «Напечатать крепление на 3D-принтере»: заказчик приглашает вас откликнуться',
     CURRENT_TIMESTAMP - INTERVAL '2 days', FALSE),
    (pg_temp.id(6134), pg_temp.id(13), 'Задание «Перепаять разъём наушников»: заказчик вернул работу на доработку',
     CURRENT_TIMESTAMP - INTERVAL '1 day', FALSE),

    (pg_temp.id(6151), pg_temp.id(15), 'Задание «Помочь с переездом в другое крыло»: вам оставили отзыв, оценка 2',
     CURRENT_TIMESTAMP - INTERVAL '21 days', TRUE),
    (pg_temp.id(6152), pg_temp.id(15), 'Задание «Сделать чертёж в КОМПАС»: заказчик сообщил о срыве срока. Спор рассмотрит модератор',
     CURRENT_TIMESTAMP - INTERVAL '2 days', FALSE),
    (pg_temp.id(6153), pg_temp.id(15), 'Вещь «Пылесос», аренда ' || pg_temp.dates(-6, -2) || ': срок аренды вышел, верните вещь',
     date_trunc('day', CURRENT_TIMESTAMP), FALSE),

    (pg_temp.id(6161), pg_temp.id(16), 'Задание «Сверстать презентацию к семинару»: вас выбрали исполнителем',
     CURRENT_TIMESTAMP - INTERVAL '2 days', TRUE),
    (pg_temp.id(6162), pg_temp.id(16), 'Событие «Мастер-класс по мобильной фотографии»: новый отзыв, оценка 5 из 5',
     CURRENT_TIMESTAMP - INTERVAL '2 hours', FALSE),

    (pg_temp.id(6181), pg_temp.id(18), 'Событие «Квиз в читальном зале»: новый отзыв, оценка 5 из 5',
     CURRENT_TIMESTAMP - INTERVAL '9 days', TRUE),
    (pg_temp.id(6182), pg_temp.id(18), 'Вещь «Микроволновка», покупка: вещь передана, сделка завершена',
     CURRENT_TIMESTAMP - INTERVAL '4 days', TRUE),

    (pg_temp.id(6191), pg_temp.id(19), 'Вещь «Готовая курсовая по матанализу»: модератор скрыл объявление. Причина: Продажа готовых учебных работ запрещена',
     CURRENT_TIMESTAMP - INTERVAL '4 days', FALSE),
    (pg_temp.id(6192), pg_temp.id(19), 'Задание «Сдать за меня онлайн-тест по английскому»: модератор скрыл объявление. Причина: Нельзя просить пройти тест за студента',
     CURRENT_TIMESTAMP - INTERVAL '3 days', FALSE),
    (pg_temp.id(6193), pg_temp.id(19), 'Событие «Распродажа билетов на концерт»: модератор скрыл объявление. Причина: Перепродажа билетов — это не событие общежития',
     CURRENT_TIMESTAMP - INTERVAL '2 days', FALSE)
ON CONFLICT DO NOTHING;

-- Чтобы у каждого пользователя было всё хотя бы по одному: своё задание, работа исполнителем,
-- вещь, сделка в барахолке, событие, запись на событие, отзывы, уведомление и запрос «Ищу вещь»

INSERT INTO public.tasks
    (id, customer_id, assignee_id, title, description, category, deadline_at, room, required_skills,
     reward_kind, price, barter_description, status, submitted_at, completed_at, created_at, applications)
VALUES
    (pg_temp.id(140), pg_temp.id(10), pg_temp.id(5), 'Повесить полку в комнате',
     'Полка из «Икеи», дрель есть, нужен второй человек.', 'Быт и переезд',
     CURRENT_TIMESTAMP - INTERVAL '5 days', '3-305', '{}', 'FREE', NULL, NULL, 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '6 days', CURRENT_TIMESTAMP - INTERVAL '6 days' + INTERVAL '2 hours',
     CURRENT_TIMESTAMP - INTERVAL '8 days',
     jsonb_build_array(pg_temp.applicant(5, 'Приду с уровнем'))),
    (pg_temp.id(141), pg_temp.id(7), pg_temp.id(14), 'Помочь с конспектом по биологии',
     'Нужно разобрать главу про клеточное дыхание и сделать схему.', 'Учёба',
     CURRENT_TIMESTAMP - INTERVAL '9 days', NULL, '{}', 'BARTER', NULL, 'Шоколадка', 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '10 days', CURRENT_TIMESTAMP - INTERVAL '10 days' + INTERVAL '3 hours',
     CURRENT_TIMESTAMP - INTERVAL '12 days',
     jsonb_build_array(pg_temp.applicant(14, 'Биология — мой профиль'))),
    (pg_temp.id(142), pg_temp.id(9), pg_temp.id(17), 'Донести холодильник',
     'Маленький холодильник с первого этажа на седьмой, лифт не работает.', 'Быт и переезд',
     CURRENT_TIMESTAMP - INTERVAL '30 days', '9-701', '{MOVING_HELP}', 'PAID', 300, NULL, 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '31 days', CURRENT_TIMESTAMP - INTERVAL '31 days' + INTERVAL '1 hour',
     CURRENT_TIMESTAMP - INTERVAL '33 days',
     jsonb_build_array(pg_temp.applicant(17, 'Помогу вечером'))),
    (pg_temp.id(143), pg_temp.id(19), pg_temp.id(20), 'Сфотографировать комнату для объявления',
     'Пять хороших фото комнаты при дневном свете.', 'Фото и дизайн',
     CURRENT_TIMESTAMP - INTERVAL '3 days', '11-215', '{PHOTOGRAPHY}', 'FREE', NULL, NULL, 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '4 days', CURRENT_TIMESTAMP - INTERVAL '4 days' + INTERVAL '5 hours',
     CURRENT_TIMESTAMP - INTERVAL '6 days',
     jsonb_build_array(pg_temp.applicant(20, 'Есть хороший телефон, сделаю'))),
    (pg_temp.id(144), pg_temp.id(16), pg_temp.id(18), 'Помочь со стендом для мероприятия',
     'Собрать стенд и повесить плакаты к студенческой конференции.', 'Фото и дизайн',
     CURRENT_TIMESTAMP - INTERVAL '7 days', NULL, '{DESIGN_SVG}', 'PAID', 500, NULL, 'COMPLETED',
     CURRENT_TIMESTAMP - INTERVAL '8 days', CURRENT_TIMESTAMP - INTERVAL '8 days' + INTERVAL '4 hours',
     CURRENT_TIMESTAMP - INTERVAL '10 days',
     jsonb_build_array(pg_temp.applicant(18, 'Делала такие стенды на прошлой конференции')))
ON CONFLICT DO NOTHING;

INSERT INTO public.tasks
    (id, customer_id, title, description, category, deadline_at, room, required_skills, min_rating,
     reward_kind, price, barter_description, status, created_at, applications, invitations, hidden_reason)
VALUES
    (pg_temp.id(145), pg_temp.id(11), 'Проверить решение задач по алгоритмам',
     'Пять задач с Codeforces, нужно найти ошибки и объяснить.', 'Программирование',
     pg_temp.day_at(5, '21:00'), NULL, '{CPP}', NULL, 'PAID', 400, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '1 day', jsonb_build_array(pg_temp.applicant(3, 'Пишу на C++, посмотрю сегодня')),
     '[]', NULL),
    (pg_temp.id(146), pg_temp.id(12), 'Помочь собрать шкаф',
     'Шкаф-купе в коробках, инструкция есть.', 'Быт и переезд',
     pg_temp.day_at(4, '20:00'), '5-512', '{}', NULL, 'FREE', NULL, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '20 hours', jsonb_build_array(pg_temp.applicant(6, 'Есть шуруповёрт')),
     '[]', NULL),
    (pg_temp.id(147), pg_temp.id(13), 'Распечатать деталь на 3D-принтере',
     'Держатель для телефона, модель пришлю.', 'Ремонт и техника',
     pg_temp.day_at(6, '18:00'), NULL, '{PRINTING_3D}', NULL, 'BARTER', NULL, 'Помогу с физикой', 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '2 days', jsonb_build_array(pg_temp.applicant(19, 'Принтер стоит в комнате')),
     '[]', NULL),
    (pg_temp.id(148), pg_temp.id(15), 'Объяснить теорию вероятностей',
     'Условная вероятность и формула Байеса перед контрольной.', 'Учёба',
     pg_temp.day_at(3, '19:00'), NULL, '{MATH_TUTORING}', NULL, 'PAID', 300, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '10 hours', jsonb_build_array(pg_temp.applicant(10, 'Могу объяснить на задачах')),
     '[]', NULL),
    (pg_temp.id(149), pg_temp.id(17), 'Перенести вещи в камеру хранения',
     'Три сумки до камеры хранения в соседнем корпусе.', 'Быт и переезд',
     pg_temp.day_at(8, '12:00'), NULL, '{}', NULL, 'FREE', NULL, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '6 days', '[]', '[]', NULL),
    (pg_temp.id(150), pg_temp.id(18), 'Сделать афишу для лекции',
     'Афиша А4 в фирменных цветах, текст готов.', 'Фото и дизайн',
     pg_temp.day_at(9, '23:59'), NULL, '{DESIGN_SVG}', NULL, 'PAID', 600, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '1 day', '[]', '[]', NULL),
    (pg_temp.id(151), pg_temp.id(20), 'Показать, где в кампусе что находится',
     'Только заселилась, нужна экскурсия по общежитию и учебным корпусам.', 'Другое',
     pg_temp.day_at(2, '17:00'), NULL, '{}', NULL, 'FREE', NULL, NULL, 'OPEN',
     CURRENT_TIMESTAMP - INTERVAL '5 hours', '[]', '[]', NULL)
ON CONFLICT DO NOTHING;

INSERT INTO public.goods
    (id, seller_id, title, description, category, condition, price, status, created_at, marketplace)
VALUES
    (pg_temp.id(240), pg_temp.id(10), 'Удлинитель на пять розеток',
     'Длина три метра, с выключателем.', 'Техника', 'Хорошее состояние', 300, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '6 days',
     '{"offer": "SALE", "terms": "FREE", "photo": "—", "building": "общежитие 3", "floor": "—", "room": "305"}'),
    (pg_temp.id(241), pg_temp.id(8), 'Утюг-отпариватель',
     'Ручной отпариватель, быстро разглаживает рубашки.', 'Посуда и быт', 'Новая', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '40 days',
     '{"offer": "RENT", "terms": "FREE", "photo": "—", "building": "общежитие 10", "floor": "—", "room": "1012"}'),
    (pg_temp.id(242), pg_temp.id(14), 'Микроскоп школьный',
     'Увеличение до 400 раз, с набором стёкол.', 'Книги и учёба', 'Есть следы использования', NULL, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '9 days',
     '{"offer": "RENT", "terms": "FEE", "rentAmount": 50, "photo": "—", "building": "общежитие 4", "floor": "—", "room": "118"}'),
    (pg_temp.id(243), pg_temp.id(16), 'Штатив для телефона',
     'Высота до полутора метров, с пультом.', 'Техника', 'Новая', 700, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '3 days',
     '{"offer": "BOTH", "terms": "FREE", "photo": "—", "building": "общежитие 7", "floor": "—", "room": "720"}'),
    (pg_temp.id(244), pg_temp.id(17), 'Электрогитара',
     'С комбиком и кабелем.', 'Другое', 'Хорошее состояние', 9000, 'PUBLISHED',
     CURRENT_TIMESTAMP - INTERVAL '20 days',
     '{"offer": "SALE", "terms": "FREE", "photo": "—", "building": "общежитие 1", "floor": "—", "room": "101"}'),
    (pg_temp.id(245), pg_temp.id(20), 'Набор кастрюль',
     'Три кастрюли с крышками, переезжаю и отдаю недорого.', 'Посуда и быт', 'Есть следы использования', 500,
     'PUBLISHED', CURRENT_TIMESTAMP - INTERVAL '1 day',
     '{"offer": "SALE", "terms": "FREE", "photo": "—", "building": "общежитие 11", "floor": "—", "room": "215"}')
ON CONFLICT DO NOTHING;

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(740), jsonb_build_object('id', pg_temp.id(740), 'applicant', pg_temp.id(16),
        'action', 'BUY', 'stage', 'PENDING',
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '1 hour'))))
WHERE id = pg_temp.id(240) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(741), jsonb_build_object('id', pg_temp.id(741), 'applicant', pg_temp.id(17),
        'action', 'RENT', 'stage', 'RETURNED', 'dates', pg_temp.period(-30, -28),
        'ownerHanded', TRUE, 'partnerReceived', TRUE, 'partnerReturned', TRUE, 'ownerAccepted', TRUE,
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '32 days'),
        'reviews', jsonb_build_object(
            pg_temp.id(8), '{"stars": 4, "comment": "Вернул вовремя"}'::jsonb,
            pg_temp.id(17), '{"stars": 5, "comment": "Хороший отпариватель"}'::jsonb))))
WHERE id = pg_temp.id(241) AND NOT marketplace ? 'requests';

UPDATE public.goods SET marketplace = marketplace || jsonb_build_object('requests', jsonb_build_object(
    pg_temp.id(742), jsonb_build_object('id', pg_temp.id(742), 'applicant', pg_temp.id(20),
        'action', 'RENT', 'stage', 'PENDING', 'dates', pg_temp.period(1, 2),
        'submitted', pg_temp.millis(CURRENT_TIMESTAMP - INTERVAL '3 hours'))))
WHERE id = pg_temp.id(242) AND NOT marketplace ? 'requests';

INSERT INTO public.events
    (id, organizer_id, title, description, category, location, starts_at, ends_at, price, capacity,
     status, cancel_reason, hidden_reason, created_at)
VALUES
    (pg_temp.id(320), pg_temp.id(10), 'Встреча о правилах площадки',
     'Рассказываю, за что скрывают объявления и как пожаловаться.', 'Учёба и лекции',
     'читальный зал общежития 3', pg_temp.day_at(6, '18:00'), pg_temp.day_at(6, '19:00'),
     NULL, NULL, 'PUBLISHED', NULL, NULL, CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (pg_temp.id(321), pg_temp.id(1), 'Разбор задач по Java',
     'Решаем задачи с прошлых контрольных.', 'Учёба и лекции', 'аудитория 202 ГК',
     pg_temp.day_at(4, '19:00'), pg_temp.day_at(4, '21:00'), NULL, 20, 'PUBLISHED', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '3 days'),
    (pg_temp.id(322), pg_temp.id(2), 'Утренняя йога',
     'Коврики есть, приходите в удобной одежде.', 'Спорт', 'спортзал общежития 2',
     pg_temp.day_at(2, '08:00'), pg_temp.day_at(2, '09:00'), NULL, 10, 'PUBLISHED', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (pg_temp.id(323), pg_temp.id(3), 'Паяем вместе',
     'Учимся паять на простых наборах, паяльники дадим.', 'Другое', 'мастерская общежития 2',
     pg_temp.day_at(5, '17:00'), pg_temp.day_at(5, '20:00'), 200, 8, 'PUBLISHED', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (pg_temp.id(324), pg_temp.id(4), 'Вечер французского кино',
     'Смотрим «Амели» с субтитрами.', 'Игры и кино', 'холл общежития 4',
     pg_temp.day_at(7, '20:00'), pg_temp.day_at(7, '22:30'), NULL, NULL, 'PUBLISHED', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (pg_temp.id(325), pg_temp.id(11), 'Турнир по шахматам',
     'Блиц, пять минут на партию.', 'Игры и кино', 'клуб общежития 1',
     pg_temp.day_at(9, '18:00'), pg_temp.day_at(9, '21:00'), NULL, 16, 'PUBLISHED', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '3 days'),
    (pg_temp.id(326), pg_temp.id(12), 'Субботник у общежития',
     'Убираем двор, перчатки и мешки выдадим.', 'Досуг и отдых', 'двор общежития 3',
     pg_temp.day_at(10, '11:00'), pg_temp.day_at(10, '14:00'), NULL, NULL, 'PUBLISHED', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (pg_temp.id(327), pg_temp.id(13), 'Лекция о космических аппаратах',
     'Как устроены спутники на орбите.', 'Учёба и лекции', 'аудитория 115 КПМ',
     pg_temp.day_at(8, '18:30'), pg_temp.day_at(8, '20:00'), NULL, NULL, 'PUBLISHED', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (pg_temp.id(328), pg_temp.id(14), 'Клуб любителей растений',
     'Обмениваемся черенками и советами.', 'Досуг и отдых', 'кухня 4 этажа, общежитие 4',
     pg_temp.day_at(11, '19:00'), NULL, NULL, NULL, 'PUBLISHED', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '4 hours'),
    (pg_temp.id(329), pg_temp.id(15), 'Футбол во дворе',
     'Собираемся на две команды.', 'Спорт', 'стадион у общежития 2',
     pg_temp.day_at(12, '16:00'), pg_temp.day_at(12, '18:00'), NULL, 14, 'DRAFT', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '5 days'),
    (pg_temp.id(330), pg_temp.id(17), 'Джем-сейшн',
     'Играем вместе, приносите инструменты.', 'Досуг и отдых', 'клуб общежития 1',
     pg_temp.day_at(13, '20:00'), pg_temp.day_at(13, '23:00'), NULL, NULL, 'PUBLISHED', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '6 days'),
    (pg_temp.id(331), pg_temp.id(20), 'Знакомство первокурсников',
     'Чай, печенье и настольные игры.', 'Праздник', 'кухня 2 этажа, общежитие 11',
     pg_temp.day_at(3, '19:00'), pg_temp.day_at(3, '21:00'), NULL, 25, 'PUBLISHED', NULL, NULL,
     CURRENT_TIMESTAMP - INTERVAL '2 hours')
ON CONFLICT DO NOTHING;

INSERT INTO public.event_registrations (event_id, user_id, created_at)
VALUES
    (pg_temp.id(321), pg_temp.id(10), CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (pg_temp.id(322), pg_temp.id(5), CURRENT_TIMESTAMP - INTERVAL '20 hours'),
    (pg_temp.id(322), pg_temp.id(8), CURRENT_TIMESTAMP - INTERVAL '18 hours'),
    (pg_temp.id(323), pg_temp.id(14), CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (pg_temp.id(324), pg_temp.id(16), CURRENT_TIMESTAMP - INTERVAL '10 hours'),
    (pg_temp.id(325), pg_temp.id(17), CURRENT_TIMESTAMP - INTERVAL '5 days'),
    (pg_temp.id(326), pg_temp.id(18), CURRENT_TIMESTAMP - INTERVAL '1 day'),
    (pg_temp.id(331), pg_temp.id(20), CURRENT_TIMESTAMP - INTERVAL '1 hour'),
    (pg_temp.id(331), pg_temp.id(12), CURRENT_TIMESTAMP - INTERVAL '30 minutes')
ON CONFLICT DO NOTHING;

INSERT INTO public.reviews
    (id, author_id, target_user_id, deal_id, target_role, rating, comment, updated_at, target_requested_deletion)
VALUES
    (pg_temp.id(530), pg_temp.id(10), pg_temp.id(5), pg_temp.id(140), 'PERFORMER', 5,
     'Полка висит ровно', CURRENT_TIMESTAMP - INTERVAL '6 days', FALSE),
    (pg_temp.id(531), pg_temp.id(5), pg_temp.id(10), pg_temp.id(140), 'CUSTOMER', 5,
     'Всё подготовил заранее', CURRENT_TIMESTAMP - INTERVAL '6 days', FALSE),
    (pg_temp.id(532), pg_temp.id(7), pg_temp.id(14), pg_temp.id(141), 'PERFORMER', 4,
     'Схема понятная, но немного опоздала', CURRENT_TIMESTAMP - INTERVAL '10 days', FALSE),
    (pg_temp.id(533), pg_temp.id(14), pg_temp.id(7), pg_temp.id(141), 'CUSTOMER', 5,
     'Шоколадка была вкусная', CURRENT_TIMESTAMP - INTERVAL '10 days', FALSE),
    (pg_temp.id(534), pg_temp.id(9), pg_temp.id(17), pg_temp.id(142), 'PERFORMER', 2,
     'Опоздал на час и уронил дверцу', CURRENT_TIMESTAMP - INTERVAL '31 days', FALSE),
    (pg_temp.id(535), pg_temp.id(17), pg_temp.id(9), pg_temp.id(142), 'CUSTOMER', 5,
     'Заплатил сразу', CURRENT_TIMESTAMP - INTERVAL '31 days', FALSE),
    (pg_temp.id(536), pg_temp.id(19), pg_temp.id(20), pg_temp.id(143), 'PERFORMER', 5,
     'Фото отличные', CURRENT_TIMESTAMP - INTERVAL '4 days', FALSE),
    (pg_temp.id(537), pg_temp.id(20), pg_temp.id(19), pg_temp.id(143), 'CUSTOMER', 5,
     'Комната очень светлая, было легко', CURRENT_TIMESTAMP - INTERVAL '4 days', FALSE),
    (pg_temp.id(538), pg_temp.id(16), pg_temp.id(18), pg_temp.id(144), 'PERFORMER', 5,
     'Стенд собрали быстро', CURRENT_TIMESTAMP - INTERVAL '8 days', FALSE),
    (pg_temp.id(539), pg_temp.id(18), pg_temp.id(16), pg_temp.id(144), 'CUSTOMER', 4,
     'Плакаты привезли в последний момент', CURRENT_TIMESTAMP - INTERVAL '8 days', FALSE)
ON CONFLICT DO NOTHING;

INSERT INTO public.notifications (id, user_id, text, created_at, read)
VALUES
    (pg_temp.id(6101), pg_temp.id(10), 'Задание «Повесить полку в комнате»: вам оставили отзыв, оценка 5',
     CURRENT_TIMESTAMP - INTERVAL '6 days', FALSE),
    (pg_temp.id(6115), pg_temp.id(11), 'Задание «Проверить решение задач по алгоритмам»: новый отклик — Алексей Кузнецов',
     CURRENT_TIMESTAMP - INTERVAL '20 hours', FALSE),
    (pg_temp.id(6125), pg_temp.id(12), 'Задание «Помочь собрать шкаф»: новый отклик — Елена Новикова',
     CURRENT_TIMESTAMP - INTERVAL '18 hours', FALSE),
    (pg_temp.id(6135), pg_temp.id(13), 'Задание «Распечатать деталь на 3D-принтере»: новый отклик — Тимур Галиев',
     CURRENT_TIMESTAMP - INTERVAL '1 day', FALSE),
    (pg_temp.id(6141), pg_temp.id(14), 'Задание «Помочь с конспектом по биологии»: заказчик принял работу, задание завершено',
     CURRENT_TIMESTAMP - INTERVAL '10 days', TRUE),
    (pg_temp.id(6142), pg_temp.id(14), 'Вещь «Микроскоп школьный», аренда ' || pg_temp.dates(1, 2) || ': новая заявка, ждёт ответа владельца',
     CURRENT_TIMESTAMP - INTERVAL '3 hours', FALSE),
    (pg_temp.id(6155), pg_temp.id(15), 'Задание «Объяснить теорию вероятностей»: новый отклик — Павел Зайцев',
     CURRENT_TIMESTAMP - INTERVAL '8 hours', FALSE),
    (pg_temp.id(6171), pg_temp.id(17), 'Задание «Донести холодильник»: вам оставили отзыв, оценка 2',
     CURRENT_TIMESTAMP - INTERVAL '31 days', TRUE),
    (pg_temp.id(6201), pg_temp.id(20), 'Задание «Сфотографировать комнату для объявления»: вас выбрали исполнителем',
     CURRENT_TIMESTAMP - INTERVAL '5 days', TRUE),
    (pg_temp.id(6202), pg_temp.id(20), 'Задание «Сфотографировать комнату для объявления»: вам оставили отзыв, оценка 5',
     CURRENT_TIMESTAMP - INTERVAL '4 days', FALSE)
ON CONFLICT DO NOTHING;

UPDATE public.users AS u SET marketplace = u.marketplace || jsonb_build_object('wanted', jsonb_build_object(
    pg_temp.id(w.request), jsonb_build_object('id', pg_temp.id(w.request), 'description', w.what,
        'conditions', w.conditions, 'expires', pg_temp.millis(CURRENT_TIMESTAMP + INTERVAL '10 days'),
        'replies', '[]'::jsonb)))
FROM (VALUES
    (804, 1, 'Настольная лампа', 'аренда на неделю'),
    (805, 2, 'Коврик для йоги', 'куплю до 800 рублей'),
    (806, 3, 'Мультиметр', 'аренда на пару дней'),
    (807, 4, 'Проектор на вечер', 'аренда бесплатно или за шоколадку'),
    (808, 6, 'Ракетка для настольного тенниса', 'куплю до 1000 рублей'),
    (809, 7, 'Пылесос', 'аренда на день'),
    (810, 9, 'Чемодан на колёсах', 'аренда на две недели'),
    (811, 10, 'Удлинитель на десять метров', 'аренда на день'),
    (812, 11, 'Шахматные часы', 'аренда на турнир'),
    (813, 12, 'Садовые перчатки', 'куплю несколько пар недорого'),
    (814, 13, 'Телескоп', 'аренда на выходные'),
    (815, 14, 'Горшки для цветов', 'возьму бесплатно'),
    (816, 15, 'Футбольный мяч', 'куплю до 1500 рублей'),
    (817, 16, 'Кольцевая лампа', 'аренда на вечер'),
    (818, 17, 'Медиатор и струны', 'куплю'),
    (819, 18, 'Рулон бумаги для плакатов', 'куплю'),
    (820, 19, 'Флешка на 64 ГБ', 'аренда на день'),
    (821, 20, 'Электрический чайник', 'куплю недорого')
) AS w(request, n, what, conditions)
WHERE u.id = pg_temp.id(w.n) AND NOT u.marketplace ? 'wanted';

COMMIT;
