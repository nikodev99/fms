-- Points de départ et périodes de clôture.
--  1. Grand livre reconstruit : origine 'DEPOSIT' (cautions) ; rien avant la date de démarrage ; périodes clôturées.
--  2. Date de mise en service des véhicules : aucun versement attendu avant (à renseigner pour les véhicules existants).
--  3. Clôtures par jour, semaine ou mois (réglage « closing.frequency ») : une clôture porte sur une période.
--  4. Reprises d'ouverture : dettes, avances et cautions des chauffeurs, réparations des véhicules, existantes à la
--     date de démarrage (réglage « operations.startDate »), sans mouvement de trésorerie.
--  5. Cautions des chauffeurs.
--  6. Échéances d'emprunt réglées avant la date de démarrage.
--
-- SQLite ne sait pas modifier une contrainte CHECK : le grand livre, le compte chauffeur et les échéances d'emprunt
-- sont reconstruits avec les mêmes identifiants. La directive ci-dessous suspend les clés étrangères pendant le
-- script ; le moteur de migration les revérifie toutes (PRAGMA foreign_key_check) avant de valider.
-- fms:foreign-keys-off

-- =================================================================================================================
-- 1. Grand livre
-- =================================================================================================================
CREATE TABLE financial_transaction_new (
                                           id             INTEGER PRIMARY KEY AUTOINCREMENT,
                                           version        INTEGER NOT NULL DEFAULT 0,
                                           tx_date        TEXT    NOT NULL,
                                           recorded_at    TEXT    NOT NULL,
                                           direction      TEXT    NOT NULL CHECK (direction IN ('INFLOW', 'OUTFLOW')),
                                           category_id    INTEGER NOT NULL REFERENCES transaction_category (id),
                                           nature         TEXT    NOT NULL,
                                           account_id     INTEGER NOT NULL REFERENCES financial_account (id),
                                           amount         INTEGER NOT NULL CHECK (amount > 0),
                                           vehicle_id     INTEGER REFERENCES vehicle (id),
                                           driver_id      INTEGER REFERENCES driver (id),
                                           label          TEXT,
                                           reference      TEXT,
                                           source         TEXT    NOT NULL CHECK (source IN ('MANUAL', 'COLLECTION', 'TRANSFER', 'CASH_CLOSING',
                                                                                             'MAINTENANCE', 'PAYROLL', 'ADVANCE', 'LOAN', 'LOAN_DISBURSEMENT',
                                                                                             'DEPOSIT')),
                                           source_id      INTEGER,
                                           reversal_of_id INTEGER UNIQUE REFERENCES financial_transaction (id),
                                           reversed_by_id INTEGER UNIQUE REFERENCES financial_transaction (id),
                                           user_name      TEXT    NOT NULL,
                                           created_at     TEXT    NOT NULL,
                                           updated_at     TEXT    NOT NULL,
                                           CHECK (source = 'MANUAL' OR source_id IS NOT NULL),
                                           CHECK (reversal_of_id IS NULL OR reversed_by_id IS NULL)
);

INSERT INTO financial_transaction_new (id, version, tx_date, recorded_at, direction, category_id, nature, account_id,
                                       amount, vehicle_id, driver_id, label, reference, source, source_id,
                                       reversal_of_id, reversed_by_id, user_name, created_at, updated_at)
SELECT id, version, tx_date, recorded_at, direction, category_id, nature, account_id, amount, vehicle_id, driver_id,
       label, reference, source, source_id, reversal_of_id, reversed_by_id, user_name, created_at, updated_at
FROM financial_transaction;

DROP TABLE financial_transaction;
ALTER TABLE financial_transaction_new RENAME TO financial_transaction;

CREATE INDEX idx_tx_account_date ON financial_transaction (account_id, tx_date);
CREATE INDEX idx_tx_date ON financial_transaction (tx_date);
CREATE INDEX idx_tx_source ON financial_transaction (source, source_id);

CREATE TRIGGER financial_transaction_no_delete
    BEFORE DELETE ON financial_transaction
BEGIN
SELECT RAISE(ABORT, 'Une transaction ne peut pas être supprimée : la contre-passer');
END;

CREATE TRIGGER financial_transaction_immutable
    BEFORE UPDATE ON financial_transaction
    WHEN NEW.tx_date <> OLD.tx_date OR NEW.direction <> OLD.direction OR NEW.category_id <> OLD.category_id
        OR NEW.nature <> OLD.nature OR NEW.source <> OLD.source OR NEW.source_id IS NOT OLD.source_id
  OR NEW.recorded_at <> OLD.recorded_at OR NEW.user_name <> OLD.user_name
  OR NEW.reversal_of_id IS NOT OLD.reversal_of_id
  OR (OLD.reversed_by_id IS NOT NULL AND NEW.reversed_by_id IS NOT OLD.reversed_by_id)
  OR ((NEW.amount <> OLD.amount OR NEW.account_id <> OLD.account_id OR NEW.vehicle_id IS NOT OLD.vehicle_id
       OR NEW.driver_id IS NOT OLD.driver_id OR NEW.label IS NOT OLD.label OR NEW.reference IS NOT OLD.reference)
      AND (OLD.source <> 'COLLECTION' OR OLD.reversed_by_id IS NOT NULL OR OLD.reversal_of_id IS NOT NULL))
BEGIN
SELECT RAISE(ABORT, 'Une transaction validée ne peut pas être modifiée : la contre-passer');
END;

-- Rien avant la date de démarrage. Sans date de démarrage, la comparaison vaut NULL : rien n'est bloqué
-- (l'application demande de la choisir).
CREATE TRIGGER financial_transaction_before_start
    BEFORE INSERT ON financial_transaction
    WHEN NEW.tx_date < (SELECT value FROM app_setting WHERE key = 'operations.startDate')
BEGIN
SELECT RAISE(ABORT, 'Date antérieure à la date de démarrage : aucune opération ne peut y être datée');
END;

-- La clôture couvre une période (jour, semaine ou mois) : rien ne se date au plus tard à la dernière clôture.
CREATE TRIGGER financial_transaction_closed_insert
    BEFORE INSERT ON financial_transaction
    WHEN EXISTS (SELECT 1 FROM cash_closing c
                 WHERE c.account_id = NEW.account_id AND c.status = 'CLOSED' AND c.closing_date >= NEW.tx_date
                   AND NOT (NEW.source = 'CASH_CLOSING' AND NEW.source_id = c.id))
BEGIN
SELECT RAISE(ABORT, 'Période clôturée pour ce compte : aucune opération ne peut y être datée');
END;

CREATE TRIGGER financial_transaction_closed_update
    BEFORE UPDATE OF amount, account_id ON financial_transaction
    WHEN (NEW.amount <> OLD.amount OR NEW.account_id <> OLD.account_id)
    AND EXISTS (SELECT 1 FROM cash_closing c
    WHERE c.account_id IN (OLD.account_id, NEW.account_id) AND c.status = 'CLOSED'
    AND c.closing_date >= OLD.tx_date)
BEGIN
SELECT RAISE(ABORT, 'Période clôturée pour ce compte : l''opération ne peut plus être modifiée');
END;

CREATE TRIGGER collection_entry_before_start
    BEFORE INSERT ON collection_entry
    WHEN NEW.entry_date < (SELECT value FROM app_setting WHERE key = 'operations.startDate')
BEGIN
SELECT RAISE(ABORT, 'Date antérieure à la date de démarrage : aucun versement ne peut y être daté');
END;

-- Cautions : entrée et sortie de trésorerie, nature « compte chauffeur » (hors résultat). Salaires des mois
-- antérieurs au démarrage. Un nom déjà pris par une catégorie de l'utilisateur est complété pour libérer le nom.
UPDATE transaction_category SET name = name || ' (1)'
WHERE system = 0 AND name IN ('Cautions reçues des chauffeurs', 'Cautions restituées aux chauffeurs',
                              'Salaires des mois antérieurs au démarrage');

INSERT INTO transaction_category (code, name, direction, nature, direct_entry, requires_vehicle, system, created_at,
                                  updated_at) VALUES
                                                  ('DEPOSIT_RECEIVED', 'Cautions reçues des chauffeurs',     'INFLOW',  'DRIVER_ACCOUNT', 0, 0, 1,
                                                   strftime('%Y-%m-%dT%H:%M:%fZ', 'now'), strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
                                                  ('DEPOSIT_RETURNED', 'Cautions restituées aux chauffeurs', 'OUTFLOW', 'DRIVER_ACCOUNT', 0, 0, 1,
                                                   strftime('%Y-%m-%dT%H:%M:%fZ', 'now'), strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
                                                  -- Salaire d'un mois commencé avant le démarrage (hors paie FMS), payé après : saisie directe.
                                                  (NULL, 'Salaires des mois antérieurs au démarrage', 'OUTFLOW', 'PAYROLL', 1, 0, 0,
                                                   strftime('%Y-%m-%dT%H:%M:%fZ', 'now'), strftime('%Y-%m-%dT%H:%M:%fZ', 'now'));

-- =================================================================================================================
-- 2. Mise en service
-- =================================================================================================================
ALTER TABLE vehicle ADD COLUMN service_date TEXT;

-- =================================================================================================================
-- 3. Périodes de clôture
-- =================================================================================================================
ALTER TABLE cash_closing ADD COLUMN period_start TEXT;
UPDATE cash_closing SET period_start = closing_date;

CREATE TRIGGER cash_closing_period_check
    BEFORE INSERT ON cash_closing
    WHEN NEW.period_start IS NULL OR NEW.period_start > NEW.closing_date
BEGIN
SELECT RAISE(ABORT, 'Période de clôture invalide');
END;

DROP TRIGGER cash_closing_frozen;
CREATE TRIGGER cash_closing_frozen
    BEFORE UPDATE ON cash_closing
    WHEN OLD.status = 'REOPENED'
        OR NEW.account_id <> OLD.account_id OR NEW.closing_date <> OLD.closing_date
        OR NEW.period_start IS NOT OLD.period_start OR NEW.actual <> OLD.actual
  OR NEW.expected <> OLD.expected OR NEW.difference <> OLD.difference
  OR (OLD.difference_transaction_id IS NOT NULL
      AND NEW.difference_transaction_id IS NOT OLD.difference_transaction_id)
BEGIN
SELECT RAISE(ABORT, 'Une clôture ne se modifie pas ; seule la dernière peut être rouverte');
END;

INSERT INTO app_setting (key, value, updated_at) VALUES
    ('closing.frequency', 'DAY', strftime('%Y-%m-%dT%H:%M:%fZ', 'now'));

-- =================================================================================================================
-- 4. Reprises d'ouverture (toujours datées de la date de démarrage)
-- =================================================================================================================
CREATE TABLE opening_entry (
                               id            INTEGER PRIMARY KEY AUTOINCREMENT,
                               version       INTEGER NOT NULL DEFAULT 0,
                               kind          TEXT    NOT NULL CHECK (kind IN ('SHORTAGE', 'OTHER_DEBT', 'ADVANCE', 'DEPOSIT', 'REPAIRS')),
                               entry_date    TEXT    NOT NULL,
                               driver_id     INTEGER REFERENCES driver (id),
                               vehicle_id    INTEGER REFERENCES vehicle (id),
                               amount        INTEGER NOT NULL CHECK (amount > 0),
                               label         TEXT    NOT NULL,
                               status        TEXT    NOT NULL CHECK (status IN ('VALID', 'CANCELLED')),
                               cancel_reason TEXT,
                               user_name     TEXT    NOT NULL,
                               recorded_at   TEXT    NOT NULL,
                               created_at    TEXT    NOT NULL,
                               updated_at    TEXT    NOT NULL,
                               CHECK ((kind = 'REPAIRS') = (vehicle_id IS NOT NULL)),
                               CHECK ((kind <> 'REPAIRS') = (driver_id IS NOT NULL)),
                               CHECK (status = 'VALID' OR cancel_reason IS NOT NULL)
);

CREATE INDEX idx_opening_entry_driver ON opening_entry (driver_id);
CREATE INDEX idx_opening_entry_vehicle ON opening_entry (vehicle_id);

CREATE TRIGGER opening_entry_at_start
    BEFORE INSERT ON opening_entry
    WHEN NEW.entry_date IS NOT (SELECT value FROM app_setting WHERE key = 'operations.startDate')
BEGIN
SELECT RAISE(ABORT, 'Une reprise d''ouverture est datée de la date de démarrage');
END;

CREATE TRIGGER opening_entry_frozen
    BEFORE UPDATE ON opening_entry
    WHEN OLD.status = 'CANCELLED' OR NEW.kind <> OLD.kind OR NEW.entry_date <> OLD.entry_date
        OR NEW.driver_id IS NOT OLD.driver_id OR NEW.vehicle_id IS NOT OLD.vehicle_id OR NEW.amount <> OLD.amount
  OR NEW.label <> OLD.label OR NEW.user_name <> OLD.user_name OR NEW.recorded_at <> OLD.recorded_at
BEGIN
SELECT RAISE(ABORT, 'Une reprise d''ouverture ne se modifie pas : l''annuler et la ressaisir');
END;

CREATE TRIGGER opening_entry_no_delete
    BEFORE DELETE ON opening_entry
BEGIN
SELECT RAISE(ABORT, 'Une reprise d''ouverture ne peut pas être supprimée : l''annuler');
END;

-- Compte chauffeur : origines 'OPENING' (reprise) et 'DEPOSIT' (caution imputée sur la dette).
CREATE TABLE driver_ledger_new (
                                   id          INTEGER PRIMARY KEY AUTOINCREMENT,
                                   version     INTEGER NOT NULL DEFAULT 0,
                                   entry_date  TEXT    NOT NULL,
                                   recorded_at TEXT    NOT NULL,
                                   driver_id   INTEGER NOT NULL REFERENCES driver (id),
                                   rubric      TEXT    NOT NULL CHECK (rubric IN ('SHORTAGE', 'ADVANCE', 'OTHER_DEBT')),
                                   amount      INTEGER NOT NULL CHECK (amount <> 0),
                                   source      TEXT    NOT NULL CHECK (source IN ('DAILY_POINT', 'REGULARISATION', 'ADVANCE', 'ADVANCE_REPAYMENT',
                                                                                  'PAYROLL', 'MANUAL', 'OPENING', 'DEPOSIT')),
                                   source_id   INTEGER,
                                   label       TEXT    NOT NULL,
                                   user_name   TEXT    NOT NULL,
                                   created_at  TEXT    NOT NULL,
                                   updated_at  TEXT    NOT NULL,
                                   CHECK (source = 'MANUAL' OR source_id IS NOT NULL)
);

INSERT INTO driver_ledger_new (id, version, entry_date, recorded_at, driver_id, rubric, amount, source, source_id,
                               label, user_name, created_at, updated_at)
SELECT id, version, entry_date, recorded_at, driver_id, rubric, amount, source, source_id, label, user_name,
       created_at, updated_at
FROM driver_ledger;

DROP TABLE driver_ledger;
ALTER TABLE driver_ledger_new RENAME TO driver_ledger;

CREATE INDEX idx_driver_ledger_driver ON driver_ledger (driver_id, entry_date);
CREATE INDEX idx_driver_ledger_source ON driver_ledger (source, source_id);

CREATE TRIGGER driver_ledger_no_update
    BEFORE UPDATE ON driver_ledger
BEGIN
SELECT RAISE(ABORT, 'Un mouvement de compte chauffeur ne se modifie pas : passer un mouvement inverse');
END;

CREATE TRIGGER driver_ledger_no_delete
    BEFORE DELETE ON driver_ledger
BEGIN
SELECT RAISE(ABORT, 'Un mouvement de compte chauffeur ne peut pas être supprimé');
END;

-- =================================================================================================================
-- 5. Cautions des chauffeurs (+ détenue en plus, − détenue en moins ; jamais négative)
-- =================================================================================================================
CREATE TABLE driver_deposit (
                                id             INTEGER PRIMARY KEY AUTOINCREMENT,
                                version        INTEGER NOT NULL DEFAULT 0,
                                driver_id      INTEGER NOT NULL REFERENCES driver (id),
                                entry_date     TEXT    NOT NULL,
                                recorded_at    TEXT    NOT NULL,
                                kind           TEXT    NOT NULL CHECK (kind IN ('OPENING', 'RECEIVED', 'RETURNED', 'APPLIED')),
                                amount         INTEGER NOT NULL CHECK (amount <> 0),
                                transaction_id INTEGER REFERENCES financial_transaction (id),
                                applied_to     TEXT    CHECK (applied_to IN ('SHORTAGE', 'ADVANCE', 'OTHER_DEBT')),
                                opening_id     INTEGER REFERENCES opening_entry (id),
                                reversal_of_id INTEGER UNIQUE REFERENCES driver_deposit (id),
                                label          TEXT    NOT NULL,
                                user_name      TEXT    NOT NULL,
                                created_at     TEXT    NOT NULL,
                                updated_at     TEXT    NOT NULL,
                                CHECK ((kind IN ('RECEIVED', 'RETURNED')) = (transaction_id IS NOT NULL)),
                                CHECK ((kind = 'APPLIED') = (applied_to IS NOT NULL)),
                                CHECK ((kind = 'OPENING') = (opening_id IS NOT NULL))
);

CREATE INDEX idx_driver_deposit_driver ON driver_deposit (driver_id, entry_date);

CREATE TRIGGER driver_deposit_never_negative
    BEFORE INSERT ON driver_deposit
    WHEN (SELECT COALESCE(SUM(amount), 0) FROM driver_deposit WHERE driver_id = NEW.driver_id) + NEW.amount < 0
BEGIN
SELECT RAISE(ABORT, 'Caution insuffisante : on ne restitue ni n''impute plus que la caution détenue');
END;

CREATE TRIGGER driver_deposit_no_update
    BEFORE UPDATE ON driver_deposit
BEGIN
SELECT RAISE(ABORT, 'Un mouvement de caution ne se modifie pas : passer le mouvement inverse');
END;

CREATE TRIGGER driver_deposit_no_delete
    BEFORE DELETE ON driver_deposit
BEGIN
SELECT RAISE(ABORT, 'Un mouvement de caution ne peut pas être supprimé');
END;

-- =================================================================================================================
-- 6. Échéances d'emprunt réglées avant la date de démarrage (emprunt déjà en cours)
-- =================================================================================================================
CREATE TABLE loan_instalment_new (
                                     id                 INTEGER PRIMARY KEY AUTOINCREMENT,
                                     version            INTEGER NOT NULL DEFAULT 0,
                                     loan_id            INTEGER NOT NULL REFERENCES loan (id),
                                     seq                INTEGER NOT NULL CHECK (seq >= 1),
                                     due_date           TEXT    NOT NULL,
                                     principal          INTEGER NOT NULL CHECK (principal >= 0),
                                     interest           INTEGER NOT NULL CHECK (interest >= 0),
                                     insurance          INTEGER NOT NULL CHECK (insurance >= 0),
                                     total              INTEGER NOT NULL,
                                     balance_after      INTEGER NOT NULL CHECK (balance_after >= 0),
                                     status             TEXT    NOT NULL CHECK (status IN ('DUE', 'PAID', 'CANCELLED', 'SETTLED_BEFORE_START')),
                                     paid_on            TEXT,
                                     account_id         INTEGER REFERENCES financial_account (id),
                                     principal_tx_id    INTEGER REFERENCES financial_transaction (id),
                                     interest_tx_id     INTEGER REFERENCES financial_transaction (id),
                                     insurance_tx_id    INTEGER REFERENCES financial_transaction (id),
                                     created_at         TEXT    NOT NULL,
                                     updated_at         TEXT    NOT NULL,
                                     UNIQUE (loan_id, seq),
                                     CHECK (total = principal + interest + insurance),
                                     CHECK ((status = 'PAID') = (paid_on IS NOT NULL AND account_id IS NOT NULL))
);

INSERT INTO loan_instalment_new (id, version, loan_id, seq, due_date, principal, interest, insurance, total,
                                 balance_after, status, paid_on, account_id, principal_tx_id, interest_tx_id,
                                 insurance_tx_id, created_at, updated_at)
SELECT id, version, loan_id, seq, due_date, principal, interest, insurance, total, balance_after, status, paid_on,
       account_id, principal_tx_id, interest_tx_id, insurance_tx_id, created_at, updated_at
FROM loan_instalment;

DROP TABLE loan_instalment;
ALTER TABLE loan_instalment_new RENAME TO loan_instalment;

CREATE INDEX idx_loan_instalment_due ON loan_instalment (status, due_date);

-- Une échéance payée ne se modifie que pour être contre-passée (retour à 'DUE', liens effacés).
CREATE TRIGGER loan_instalment_paid_frozen
    BEFORE UPDATE ON loan_instalment
    WHEN OLD.status = 'PAID' AND NEW.status = 'PAID'
BEGIN
SELECT RAISE(ABORT, 'Une échéance payée ne peut pas être modifiée : contre-passer le paiement');
END;

CREATE TRIGGER loan_instalment_paid_no_delete
    BEFORE DELETE ON loan_instalment
    WHEN OLD.status IN ('PAID', 'SETTLED_BEFORE_START')
BEGIN
SELECT RAISE(ABORT, 'Une échéance payée ne peut pas être supprimée');
END;

-- Seule une échéance due avant la date de démarrage peut être « réglée avant le démarrage ».
CREATE TRIGGER loan_instalment_settled_before_start
    BEFORE UPDATE OF status ON loan_instalment
    WHEN NEW.status = 'SETTLED_BEFORE_START' AND OLD.status <> 'SETTLED_BEFORE_START'
        AND NOT (NEW.due_date < (SELECT value FROM app_setting WHERE key = 'operations.startDate'))
BEGIN
SELECT RAISE(ABORT, 'Seule une échéance due avant la date de démarrage peut être réglée avant le démarrage');
END;
