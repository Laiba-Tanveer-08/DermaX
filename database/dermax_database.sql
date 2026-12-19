-- =====================================================================
-- DermaX : AI-Powered Personalized Skincare Companion
-- SQLite database script (tables, keys, indexes, views, sample data)
--
-- Run:  sqlite3 dermax.db ".read dermax_database.sql"
--
-- WARNING: running this again DELETES all DermaX tables and recreates them.
-- =====================================================================

PRAGMA foreign_keys = OFF;
BEGIN TRANSACTION;

DROP VIEW  IF EXISTS vw_ProductWarnings;
DROP VIEW  IF EXISTS vw_SkinProgress;
DROP TABLE IF EXISTS ChatHistory;
DROP TABLE IF EXISTS Recommendations;
DROP TABLE IF EXISTS StepCompletions;
DROP TABLE IF EXISTS RoutineReminders;
DROP TABLE IF EXISTS RoutineSteps;
DROP TABLE IF EXISTS Routines;
DROP TABLE IF EXISTS EnvironmentData;
DROP TABLE IF EXISTS SafetyAlerts;
DROP TABLE IF EXISTS ScanMetrics;
DROP TABLE IF EXISTS SkinScans;
DROP TABLE IF EXISTS UserProducts;
DROP TABLE IF EXISTS ProductIngredients;
DROP TABLE IF EXISTS Products;
DROP TABLE IF EXISTS UserSensitivities;
DROP TABLE IF EXISTS UserConcerns;
DROP TABLE IF EXISTS IngredientRules;
DROP TABLE IF EXISTS IngredientConcerns;
DROP TABLE IF EXISTS Ingredients;
DROP TABLE IF EXISTS Concerns;
DROP TABLE IF EXISTS Users;

-- ---------------------------------------------------------------------
-- 1. USER PROFILE
-- ---------------------------------------------------------------------
CREATE TABLE Users (
    userId          INTEGER PRIMARY KEY AUTOINCREMENT,
    name            TEXT    NOT NULL,
    email           TEXT    UNIQUE,
    ageGroup        TEXT    CHECK (ageGroup IN ('Under 18','18-24','25-34','35-44','45+')),
    skinType        TEXT    CHECK (skinType IN ('Normal','Oily','Dry','Combination','Sensitive')),
    skincareGoals   TEXT,
    budget          TEXT    CHECK (budget IN ('Low','Medium','High')),
    lifestyle       TEXT,
    outdoorActivity TEXT    CHECK (outdoorActivity IN ('Low','Moderate','High')),
    preferences     TEXT,
    city            TEXT,
    latitude        REAL    CHECK (latitude  BETWEEN -90  AND 90),
    longitude       REAL    CHECK (longitude BETWEEN -180 AND 180),
    locationAllowed INTEGER NOT NULL DEFAULT 0 CHECK (locationAllowed IN (0,1)),
    createdAt       TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE Concerns (
    concernId INTEGER PRIMARY KEY AUTOINCREMENT,
    name      TEXT NOT NULL UNIQUE
);

CREATE TABLE UserConcerns (
    userId    INTEGER NOT NULL REFERENCES Users(userId)       ON DELETE CASCADE,
    concernId INTEGER NOT NULL REFERENCES Concerns(concernId) ON DELETE CASCADE,
    PRIMARY KEY (userId, concernId)
);

-- ---------------------------------------------------------------------
-- 2. INGREDIENTS AND COMPATIBILITY RULES
-- ---------------------------------------------------------------------
CREATE TABLE Ingredients (
    ingredientId INTEGER PRIMARY KEY AUTOINCREMENT,
    name         TEXT    NOT NULL UNIQUE COLLATE NOCASE,
    purpose      TEXT    NOT NULL,
    usageInfo    TEXT,
    precautions  TEXT,
    isActive     INTEGER NOT NULL DEFAULT 0 CHECK (isActive IN (0,1))
);

CREATE TABLE IngredientConcerns (
    ingredientId INTEGER NOT NULL REFERENCES Ingredients(ingredientId) ON DELETE CASCADE,
    concernId    INTEGER NOT NULL REFERENCES Concerns(concernId)       ON DELETE CASCADE,
    PRIMARY KEY (ingredientId, concernId)
);

-- Each pair is stored once, with the smaller id first.
CREATE TABLE IngredientRules (
    ruleId        INTEGER PRIMARY KEY AUTOINCREMENT,
    ingredientAId INTEGER NOT NULL REFERENCES Ingredients(ingredientId) ON DELETE CASCADE,
    ingredientBId INTEGER NOT NULL REFERENCES Ingredients(ingredientId) ON DELETE CASCADE,
    ruleType      TEXT    NOT NULL CHECK (ruleType IN ('Conflict','Redundant','Beneficial')),
    severity      TEXT    NOT NULL CHECK (severity IN ('Info','Low','Medium','High')),
    message       TEXT    NOT NULL,
    advice        TEXT,
    CHECK (ingredientAId < ingredientBId),
    UNIQUE (ingredientAId, ingredientBId)
);

CREATE TABLE UserSensitivities (
    sensitivityId INTEGER PRIMARY KEY AUTOINCREMENT,
    userId        INTEGER NOT NULL REFERENCES Users(userId) ON DELETE CASCADE,
    ingredientId  INTEGER REFERENCES Ingredients(ingredientId) ON DELETE SET NULL,
    description   TEXT    NOT NULL,          -- sensitivity or product to avoid
    UNIQUE (userId, description)
);

-- ---------------------------------------------------------------------
-- 3. PRODUCTS (catalogue + products scanned/owned by users)
-- ---------------------------------------------------------------------
CREATE TABLE Products (
    productId  INTEGER PRIMARY KEY AUTOINCREMENT,
    name       TEXT    NOT NULL,
    brand      TEXT,
    category   TEXT    NOT NULL CHECK (category IN
               ('Cleanser','Toner','Serum','Treatment','Moisturizer','Sunscreen','Mask','Other')),
    usageInfo  TEXT,
    priceRange TEXT    CHECK (priceRange IN ('Low','Medium','High')),
    imagePath  TEXT,
    ocrRawText TEXT,                         -- raw text read by ML Kit
    createdAt  TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE ProductIngredients (
    productId    INTEGER NOT NULL REFERENCES Products(productId)       ON DELETE CASCADE,
    ingredientId INTEGER NOT NULL REFERENCES Ingredients(ingredientId) ON DELETE CASCADE,
    PRIMARY KEY (productId, ingredientId)
);

CREATE TABLE UserProducts (
    userId    INTEGER NOT NULL REFERENCES Users(userId)       ON DELETE CASCADE,
    productId INTEGER NOT NULL REFERENCES Products(productId) ON DELETE CASCADE,
    isInUse   INTEGER NOT NULL DEFAULT 1 CHECK (isInUse IN (0,1)),
    addedAt   TEXT    NOT NULL DEFAULT (datetime('now')),
    PRIMARY KEY (userId, productId)
);

-- ---------------------------------------------------------------------
-- 4. SKIN SCANS, PROGRESS AND SAFETY ALERTS
-- ---------------------------------------------------------------------
CREATE TABLE SkinScans (
    scanId            INTEGER PRIMARY KEY AUTOINCREMENT,
    userId            INTEGER NOT NULL REFERENCES Users(userId) ON DELETE CASCADE,
    scanDate          TEXT    NOT NULL DEFAULT (datetime('now')),
    imagePath         TEXT,
    estimatedSkinType TEXT    CHECK (estimatedSkinType IN ('Normal','Oily','Dry','Combination','Sensitive')),
    summary           TEXT,
    isSampleData      INTEGER NOT NULL DEFAULT 1 CHECK (isSampleData IN (0,1))
);

-- One row per indicator per scan. Score: 0 = not visible, 100 = very prominent.
CREATE TABLE ScanMetrics (
    scanId INTEGER NOT NULL REFERENCES SkinScans(scanId) ON DELETE CASCADE,
    metric TEXT    NOT NULL CHECK (metric IN
           ('Acne','Redness','Dark Spots','Pigmentation','Pores','Uneven Tone',
            'Oiliness','Dryness','Texture','Under Eye')),
    score  INTEGER NOT NULL CHECK (score BETWEEN 0 AND 100),
    PRIMARY KEY (scanId, metric)
);

CREATE TABLE SafetyAlerts (
    alertId   INTEGER PRIMARY KEY AUTOINCREMENT,
    userId    INTEGER NOT NULL REFERENCES Users(userId) ON DELETE CASCADE,
    scanId    INTEGER REFERENCES SkinScans(scanId) ON DELETE SET NULL,
    message   TEXT    NOT NULL,
    isRead    INTEGER NOT NULL DEFAULT 0 CHECK (isRead IN (0,1)),
    createdAt TEXT    NOT NULL DEFAULT (datetime('now'))
);

-- ---------------------------------------------------------------------
-- 5. ENVIRONMENT, ROUTINES AND REMINDERS
-- ---------------------------------------------------------------------
CREATE TABLE EnvironmentData (
    environmentId INTEGER PRIMARY KEY AUTOINCREMENT,
    userId        INTEGER NOT NULL REFERENCES Users(userId) ON DELETE CASCADE,
    city          TEXT,
    temperatureC  REAL,
    humidity      REAL CHECK (humidity BETWEEN 0 AND 100),
    uvIndex       REAL CHECK (uvIndex >= 0),
    climate       TEXT,
    recordedAt    TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE Routines (
    routineId     INTEGER PRIMARY KEY AUTOINCREMENT,
    userId        INTEGER NOT NULL REFERENCES Users(userId) ON DELETE CASCADE,
    scanId        INTEGER REFERENCES SkinScans(scanId)             ON DELETE SET NULL,
    environmentId INTEGER REFERENCES EnvironmentData(environmentId) ON DELETE SET NULL,
    routineType   TEXT    NOT NULL CHECK (routineType IN ('Morning','Evening')),
    isActive      INTEGER NOT NULL DEFAULT 1 CHECK (isActive IN (0,1)),
    createdAt     TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE RoutineSteps (
    stepId      INTEGER PRIMARY KEY AUTOINCREMENT,
    routineId   INTEGER NOT NULL REFERENCES Routines(routineId) ON DELETE CASCADE,
    productId   INTEGER REFERENCES Products(productId) ON DELETE SET NULL,
    stepOrder   INTEGER NOT NULL CHECK (stepOrder > 0),
    instruction TEXT    NOT NULL,
    reason      TEXT,                        -- why this step is recommended
    UNIQUE (routineId, stepOrder)
);

CREATE TABLE RoutineReminders (
    reminderId   INTEGER PRIMARY KEY AUTOINCREMENT,
    routineId    INTEGER NOT NULL REFERENCES Routines(routineId) ON DELETE CASCADE,
    reminderTime TEXT    NOT NULL,           -- HH:MM (24-hour)
    daysOfWeek   TEXT    NOT NULL DEFAULT 'Mon,Tue,Wed,Thu,Fri,Sat,Sun',
    isEnabled    INTEGER NOT NULL DEFAULT 1 CHECK (isEnabled IN (0,1))
);

CREATE TABLE StepCompletions (
    stepId        INTEGER NOT NULL REFERENCES RoutineSteps(stepId) ON DELETE CASCADE,
    completedDate TEXT    NOT NULL DEFAULT (date('now')),
    PRIMARY KEY (stepId, completedDate)
);

-- ---------------------------------------------------------------------
-- 6. RECOMMENDATIONS AND AI CHAT
-- ---------------------------------------------------------------------
CREATE TABLE Recommendations (
    recommendationId INTEGER PRIMARY KEY AUTOINCREMENT,
    userId           INTEGER NOT NULL REFERENCES Users(userId) ON DELETE CASCADE,
    category         TEXT    NOT NULL,
    productId        INTEGER REFERENCES Products(productId) ON DELETE SET NULL,
    reason           TEXT    NOT NULL,
    createdAt        TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE ChatHistory (
    chatId   INTEGER PRIMARY KEY AUTOINCREMENT,
    userId   INTEGER NOT NULL REFERENCES Users(userId) ON DELETE CASCADE,
    question TEXT    NOT NULL,
    response TEXT,
    askedAt  TEXT    NOT NULL DEFAULT (datetime('now'))
);

-- ---------------------------------------------------------------------
-- INDEXES
-- ---------------------------------------------------------------------
CREATE INDEX idx_scans_user      ON SkinScans(userId, scanDate);
CREATE INDEX idx_prodingr_ingr   ON ProductIngredients(ingredientId);
CREATE INDEX idx_userprod_prod   ON UserProducts(productId);
CREATE INDEX idx_routines_user   ON Routines(userId);
CREATE INDEX idx_env_user        ON EnvironmentData(userId, recordedAt);
CREATE INDEX idx_alerts_user     ON SafetyAlerts(userId);
CREATE INDEX idx_reco_user       ON Recommendations(userId);
CREATE INDEX idx_reminders_rtn   ON RoutineReminders(routineId);
CREATE INDEX idx_chat_user       ON ChatHistory(userId, askedAt);

-- ---------------------------------------------------------------------
-- VIEWS
-- ---------------------------------------------------------------------
-- Compatibility checker: warnings between two DIFFERENT products a user is using.
CREATE VIEW vw_ProductWarnings AS
SELECT DISTINCT
       ua.userId,
       p1.name AS productA, i1.name AS ingredientA,
       p2.name AS productB, i2.name AS ingredientB,
       r.ruleType, r.severity, r.message, r.advice
FROM IngredientRules r
JOIN ProductIngredients a ON a.ingredientId = r.ingredientAId
JOIN ProductIngredients b ON b.ingredientId = r.ingredientBId AND b.productId <> a.productId
JOIN UserProducts ua      ON ua.productId = a.productId AND ua.isInUse = 1
JOIN UserProducts ub      ON ub.productId = b.productId AND ub.isInUse = 1 AND ub.userId = ua.userId
JOIN Products p1          ON p1.productId = a.productId
JOIN Products p2          ON p2.productId = b.productId
JOIN Ingredients i1       ON i1.ingredientId = r.ingredientAId
JOIN Ingredients i2       ON i2.ingredientId = r.ingredientBId
WHERE r.ruleType <> 'Beneficial';

-- Progress tracking: each score with its change since the previous scan.
CREATE VIEW vw_SkinProgress AS
SELECT s.userId, s.scanId, s.scanDate, m.metric, m.score,
       m.score - (SELECT pm.score
                  FROM SkinScans ps
                  JOIN ScanMetrics pm ON pm.scanId = ps.scanId AND pm.metric = m.metric
                  WHERE ps.userId = s.userId AND ps.scanDate < s.scanDate
                  ORDER BY ps.scanDate DESC LIMIT 1) AS changeFromPrevious
FROM SkinScans s
JOIN ScanMetrics m ON m.scanId = s.scanId;

-- =====================================================================
-- SAMPLE DATA (demo only)
-- =====================================================================
INSERT INTO Users (userId,name,email,ageGroup,skinType,skincareGoals,budget,lifestyle,outdoorActivity,preferences,city,latitude,longitude,locationAllowed) VALUES
(1,'Demo User','demo@dermax.app','18-24','Combination','Clear acne and even skin tone','Medium','Student','Moderate','Fragrance-free','Islamabad',33.6844,73.0479,1);

INSERT INTO Concerns (concernId,name) VALUES
(1,'Acne'),(2,'Redness'),(3,'Pigmentation'),(4,'Large Pores'),(5,'Dryness'),(6,'Oiliness'),(7,'Sun Protection'),(8,'Uneven Tone');

INSERT INTO UserConcerns VALUES (1,1),(1,3),(1,6);

INSERT INTO Ingredients (ingredientId,name,purpose,usageInfo,precautions,isActive) VALUES
(1,'Salicylic Acid','Unclogs pores and helps with acne','Start a few times a week','May cause dryness or irritation',1),
(2,'Glycolic Acid','Exfoliates the skin surface','Use in the evening','Increases sun sensitivity; wear sunscreen',1),
(3,'Retinol','Helps with acne, texture and fine lines','Use in the evening','Can irritate; avoid in pregnancy; wear sunscreen',1),
(4,'Benzoyl Peroxide','Reduces acne-causing bacteria','Apply a thin layer','Can dry skin and bleach fabric',1),
(5,'Vitamin C','Antioxidant that helps brighten skin','Use in the morning','May sting sensitive skin',1),
(6,'Niacinamide','Helps with oil, redness and skin barrier','Morning or evening','Usually well tolerated',1),
(7,'Hyaluronic Acid','Hydrates the skin','Morning or evening','Usually well tolerated',0),
(8,'Ceramides','Support the skin barrier','Morning or evening','Usually well tolerated',0),
(9,'Zinc Oxide','Mineral UV filter','Last morning step; reapply outdoors','May leave a white cast',1),
(10,'Glycerin','Attracts moisture to the skin','Morning or evening','Usually well tolerated',0);

INSERT INTO IngredientConcerns VALUES
(1,1),(1,4),(1,6),(2,3),(2,8),(3,1),(3,3),(4,1),(5,3),(5,8),(6,2),(6,4),(6,6),(7,5),(8,5),(9,7),(10,5);

INSERT INTO IngredientRules (ingredientAId,ingredientBId,ruleType,severity,message,advice) VALUES
(1,2,'Redundant','Medium','Two exfoliating acids can over-exfoliate','Use only one, or alternate days'),
(1,3,'Conflict','Medium','Together they can increase irritation','Use on alternate evenings'),
(2,3,'Conflict','High','High chance of irritation when layered','Use on alternate evenings'),
(3,4,'Conflict','Medium','Can irritate; some retinoids are also degraded','Apply at different times of day'),
(2,5,'Conflict','Low','Layering two acidic products may sting','Vitamin C in the morning, glycolic acid at night'),
(3,7,'Beneficial','Info','Hyaluronic acid helps offset dryness from retinol',NULL),
(3,8,'Beneficial','Info','Ceramides support the barrier while using retinol',NULL),
(5,9,'Beneficial','Info','Vitamin C pairs well with sunscreen in the morning',NULL);

INSERT INTO UserSensitivities (userId,ingredientId,description) VALUES (1,NULL,'Fragrance');

INSERT INTO Products (productId,name,brand,category,usageInfo,priceRange) VALUES
(1,'Clarifying Cleanser','Sample Brand','Cleanser','Morning and evening','Low'),
(2,'Glow Serum','Sample Brand','Serum','Morning','Medium'),
(3,'Night Renewal Serum','Sample Brand','Treatment','Evening','Medium'),
(4,'Daily Moisturizer','Sample Brand','Moisturizer','Morning and evening','Low'),
(5,'Mineral Sunscreen SPF 50','Sample Brand','Sunscreen','Every morning','Medium'),
(6,'Exfoliating Toner','Sample Brand','Toner','Evening','Low');

INSERT INTO ProductIngredients VALUES
(1,1),(1,10),(2,5),(2,7),(3,3),(4,6),(4,8),(4,10),(5,9),(6,2);

INSERT INTO UserProducts (userId,productId) VALUES (1,1),(1,2),(1,3),(1,4),(1,5),(1,6);

INSERT INTO SkinScans (scanId,userId,scanDate,estimatedSkinType,summary) VALUES
(1,1,'2026-12-01 09:00:00','Combination','Sample result: moderate acne and oiliness'),
(2,1,'2026-12-14 09:00:00','Combination','Sample result: slight improvement');

INSERT INTO ScanMetrics VALUES
(1,'Acne',60),(1,'Redness',35),(1,'Pigmentation',45),(1,'Pores',50),(1,'Oiliness',65),
(2,'Acne',48),(2,'Redness',30),(2,'Pigmentation',43),(2,'Pores',49),(2,'Oiliness',55);

INSERT INTO SafetyAlerts (userId,scanId,message) VALUES
(1,2,'This is an estimate, not a diagnosis. See a dermatologist if a skin change persists or worsens.');

INSERT INTO EnvironmentData (environmentId,userId,city,temperatureC,humidity,uvIndex,climate) VALUES
(1,1,'Islamabad',16,55,3,'Cool winter');

INSERT INTO Routines (routineId,userId,scanId,environmentId,routineType) VALUES
(1,1,2,1,'Morning'),(2,1,2,1,'Evening');

INSERT INTO RoutineSteps (routineId,productId,stepOrder,instruction,reason) VALUES
(1,1,1,'Cleanse gently','Removes excess oil'),
(1,2,2,'Apply vitamin C serum','Targets pigmentation'),
(1,4,3,'Moisturize','Supports the skin barrier'),
(1,5,4,'Apply sunscreen','Protects against UV'),
(2,1,1,'Cleanse gently','Removes dirt and sunscreen'),
(2,3,2,'Apply retinol (alternate nights)','Targets acne and texture'),
(2,4,3,'Moisturize','Reduces dryness');

INSERT INTO RoutineReminders (routineId,reminderTime) VALUES (1,'08:00'),(2,'21:30');

INSERT INTO StepCompletions (stepId,completedDate) VALUES (1,'2026-12-14'),(2,'2026-12-14');

INSERT INTO Recommendations (userId,category,productId,reason) VALUES
(1,'Sunscreen',5,'Daily UV protection helps stop pigmentation getting darker');

INSERT INTO ChatHistory (userId,question,response) VALUES
(1,'Can I use retinol and glycolic acid together?','Layering them can irritate the skin. Use them on alternate evenings.');

COMMIT;
PRAGMA foreign_keys = ON;
