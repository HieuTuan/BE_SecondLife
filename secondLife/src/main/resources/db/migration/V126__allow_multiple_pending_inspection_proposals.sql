-- Allow multiple competing buyer inspection proposals (WAITING_SELLER_APPROVAL, WAITING_BUYER_APPROVAL)
-- while the listing stays ACTIVE; lock uniqueness only once an inspection commits past approval negotiation.
DROP INDEX IF EXISTS uq_inspection_orders_one_active_per_post;

CREATE UNIQUE INDEX IF NOT EXISTS uq_inspection_orders_one_active_per_post
    ON inspection_orders (post_id)
    WHERE status NOT IN (
        'CANCELLED',
        'FAILED',
        'PAYMENT_EXPIRED',
        'COMPLETED',
        'WAITING_SELLER_APPROVAL',
        'WAITING_BUYER_APPROVAL'
    );

-- Prevent the same buyer from opening multiple simultaneous pending proposals on the same post.
CREATE UNIQUE INDEX IF NOT EXISTS uq_inspection_orders_one_pending_proposal_per_buyer_post
    ON inspection_orders (post_id, buyer_id)
    WHERE buyer_id IS NOT NULL
      AND status IN ('WAITING_SELLER_APPROVAL', 'WAITING_BUYER_APPROVAL');
