BEGIN;
\if :{?upgrade_goods}
\else

CREATE TYPE public.listing_status AS ENUM ('DRAFT', 'PUBLISHED', 'ARCHIVED');
CREATE TYPE public.task_status AS ENUM (
    'OPEN', 'REOPENED', 'IN_PROGRESS', 'IN_REVIEW',
    'REWORK', 'DISPUTED', 'COMPLETED', 'CANCELLED'
);
CREATE TYPE public.task_reward_kind AS ENUM ('PAID', 'BARTER', 'FREE');

CREATE TABLE public.users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(254) NOT NULL UNIQUE
        CONSTRAINT users_email_phystech_check
        CHECK (email ~* '^[^[:space:]@]+@phystech[.]edu$'),
    password_hash TEXT NOT NULL,
    phone VARCHAR(12) NOT NULL UNIQUE CHECK (phone ~ '^[+]7[0-9]{10}$'),
    school VARCHAR(10) NOT NULL,
    course SMALLINT NOT NULL CHECK (course BETWEEN 1 AND 6),
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT LOCALTIMESTAMP,
    name TEXT NOT NULL,
    skills TEXT[] NOT NULL DEFAULT '{}',
    skills_description TEXT,
    room TEXT,
    is_moderator BOOLEAN NOT NULL DEFAULT FALSE,
    blocked_at TIMESTAMPTZ,
    blocked_by UUID REFERENCES public.users(id) ON DELETE RESTRICT,
    block_reason TEXT,
    CONSTRAINT users_block_details_check CHECK (
        (blocked_at IS NULL AND blocked_by IS NULL AND block_reason IS NULL)
        OR (blocked_at IS NOT NULL AND blocked_by IS NOT NULL
            AND block_reason IS NOT NULL AND btrim(block_reason) <> '')
    )
);

CREATE TABLE public.goods (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    seller_id UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    title VARCHAR(200) NOT NULL CHECK (btrim(title) <> ''),
    description TEXT NOT NULL CHECK (btrim(description) <> ''),
    category TEXT NOT NULL CHECK (btrim(category) <> ''),
    condition VARCHAR(30) NOT NULL CHECK (btrim(condition) <> ''),
    price NUMERIC(12,2) CHECK (price >= 0 AND price <> 'NaN'::numeric),
    status public.listing_status NOT NULL DEFAULT 'DRAFT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE public.events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organizer_id UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    title VARCHAR(200) NOT NULL CHECK (btrim(title) <> ''),
    description TEXT NOT NULL CHECK (btrim(description) <> ''),
    category TEXT NOT NULL CHECK (btrim(category) <> ''),
    location VARCHAR(250) NOT NULL CHECK (btrim(location) <> ''),
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ CHECK (ends_at > starts_at),
    price NUMERIC(12,2) CHECK (price >= 0 AND price <> 'NaN'::numeric),
    status public.listing_status NOT NULL DEFAULT 'DRAFT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE public.tasks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    assignee_id UUID REFERENCES public.users(id) ON DELETE RESTRICT,
    title VARCHAR(200) NOT NULL CHECK (btrim(title) <> ''),
    description TEXT NOT NULL CHECK (btrim(description) <> ''),
    category TEXT NOT NULL CHECK (btrim(category) <> ''),
    deadline_at TIMESTAMPTZ NOT NULL,
    room TEXT,
    required_skills TEXT[] NOT NULL DEFAULT '{}',
    min_rating NUMERIC(3,2) CHECK (min_rating BETWEEN 1 AND 5),
    reward_kind public.task_reward_kind NOT NULL,
    price NUMERIC(12,2) CHECK (price > 0 AND price <> 'NaN'::numeric),
    barter_description TEXT,
    status public.task_status NOT NULL DEFAULT 'OPEN',
    submitted_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    applications JSONB NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(applications) = 'array'),
    invitations JSONB NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(invitations) = 'array'),
    reviews JSONB NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(reviews) = 'array'),
    history JSONB NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(history) = 'array'),
    notifications JSONB NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(notifications) = 'array'),

    CONSTRAINT tasks_reward_check CHECK (
        (reward_kind = 'PAID' AND barter_description IS NULL)
        OR (reward_kind = 'BARTER' AND price IS NULL)
        OR (reward_kind = 'FREE' AND price IS NULL AND barter_description IS NULL)
    ),
    CONSTRAINT tasks_distinct_participants CHECK (customer_id <> assignee_id),
    CONSTRAINT tasks_assignment_check CHECK (
        (assignee_id IS NULL) = (status IN ('OPEN', 'REOPENED', 'CANCELLED'))
    ),
    CONSTRAINT tasks_review_timestamp_check CHECK (
        status NOT IN ('IN_REVIEW', 'DISPUTED', 'COMPLETED') OR submitted_at IS NOT NULL
    ),
    CONSTRAINT tasks_completion_timestamp_check CHECK (
        (completed_at IS NOT NULL) = (status = 'COMPLETED')
        AND (completed_at IS NULL OR completed_at >= submitted_at)
    )
);

CREATE INDEX goods_seller_id_idx ON public.goods(seller_id);
CREATE INDEX events_organizer_id_idx ON public.events(organizer_id);
CREATE INDEX tasks_customer_id_idx ON public.tasks(customer_id);
CREATE INDEX tasks_assignee_id_idx ON public.tasks(assignee_id);

\endif
ALTER TABLE public.goods ADD COLUMN IF NOT EXISTS marketplace JSONB NOT NULL DEFAULT '{}';
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS marketplace JSONB NOT NULL DEFAULT '{}';
ALTER TABLE public.goods ADD COLUMN IF NOT EXISTS hidden_reason TEXT;
ALTER TABLE public.events ADD COLUMN IF NOT EXISTS hidden_reason TEXT;
ALTER TABLE public.tasks ADD COLUMN IF NOT EXISTS hidden_reason TEXT;

CREATE TABLE IF NOT EXISTS public.complaints (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_kind VARCHAR(10) NOT NULL CHECK (listing_kind IN ('TASK', 'GOOD', 'EVENT')),
    listing_id UUID NOT NULL,
    author_id UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    reason TEXT NOT NULL CHECK (btrim(reason) <> ''),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolution TEXT,
    moderator_id UUID REFERENCES public.users(id) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS complaints_listing_id_idx ON public.complaints(listing_id);

ALTER TABLE public.events ADD COLUMN IF NOT EXISTS capacity INTEGER CHECK (capacity > 0);

CREATE TABLE IF NOT EXISTS public.event_registrations (
    event_id UUID NOT NULL REFERENCES public.events(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (event_id, user_id)
);
CREATE INDEX IF NOT EXISTS event_registrations_user_id_idx ON public.event_registrations(user_id);

CREATE TABLE IF NOT EXISTS public.reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    author_id UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    target_user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    deal_id UUID NOT NULL,
    target_role VARCHAR(20) NOT NULL
        CHECK (target_role IN ('CUSTOMER', 'PERFORMER', 'EVENT_ORGANIZER', 'ITEM_OWNER_RENTER')),
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment TEXT NOT NULL DEFAULT '',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    author_requested_deletion BOOLEAN NOT NULL DEFAULT FALSE,
    target_requested_deletion BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT reviews_distinct_users CHECK (author_id <> target_user_id),
    CONSTRAINT reviews_one_per_deal UNIQUE (author_id, deal_id)
);
CREATE INDEX IF NOT EXISTS reviews_target_user_id_idx ON public.reviews(target_user_id);

CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    text TEXT NOT NULL CHECK (btrim(text) <> ''),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX IF NOT EXISTS notifications_user_id_idx ON public.notifications(user_id);

ALTER TABLE public.events ADD COLUMN IF NOT EXISTS cancel_reason TEXT CHECK (btrim(cancel_reason) <> '');
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS profile JSONB;
ALTER TABLE public.tasks ADD COLUMN IF NOT EXISTS dispute_opened_by UUID REFERENCES public.users(id) ON DELETE RESTRICT;
ALTER TABLE public.tasks ADD COLUMN IF NOT EXISTS dispute_reason TEXT;
ALTER TABLE public.tasks DROP CONSTRAINT IF EXISTS tasks_review_timestamp_check;
ALTER TABLE public.tasks ADD CONSTRAINT tasks_review_timestamp_check
    CHECK (status <> 'IN_REVIEW' OR submitted_at IS NOT NULL);
COMMIT;
