# Физтех.Среда

## Запуск

Нужны Java 25, Maven и Docker Desktop.

1. Запустить базу данных:

```
docker compose up -d
```

2. Запустить приложение:

```
mvn -q compile exec:java -Dexec.mainClass=phystechsreda.Main
```

Если Docker не запущен, приложение работает без базы и хранит аккаунты в памяти.

## Управление

`1` — регистрация, `2` — вход, Esc и Enter — назад или выход.

## Регистрация

Почта `@phystech.edu`, пароль от 8 символов, телефон `+7XXXXXXXXXX`, школа из списка, курс 1–6.

## База данных

Посмотреть пользователей:

```
docker compose exec db psql -U sreda -d sreda -c "SELECT * FROM users;"
```

Удалить все данные:

```
docker compose down -v
```
