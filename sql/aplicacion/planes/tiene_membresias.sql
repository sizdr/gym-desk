SELECT EXISTS (
    SELECT 1
    FROM membresia
    WHERE plan_id = :id
)
