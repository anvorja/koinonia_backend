-- What each person does not want on their phones. The list of the application still shows it.
CREATE TABLE notices.silenced_topic (
    account_id uuid NOT NULL,
    topic      text NOT NULL CHECK (topic IN ('CONTACTS', 'FAMILY', 'PRAYER', 'GROUPS', 'SERVICE', 'WELCOME',
                                              'TRIPS', 'OFFICE')),
    PRIMARY KEY (account_id, topic)
);
