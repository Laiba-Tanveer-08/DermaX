package com.example.dermax.data

/**
 * Demo data so every screen has something to show.
 *
 * statements        -> run when the database is created for the first time
 * upgradeStatements -> run once when an existing version 2 database is upgraded to version 3
 *                      (they give the old demo rows the new columns, and never touch rows the user changed)
 *
 * Both lists end with exactly the same demo data.
 *
 * Ingredient links for the demo products are NOT written here: IngredientBackfill creates them
 * right after these statements (see AppDatabase), so the demo data uses the same code path as a real upgrade.
 */
object SampleData {

    val statements = listOf(
        """INSERT INTO Users (id,name,email,age,location,ageGroup,skinType,concerns,sensitivities,budget,budgetAmount,productPreference,routineStartDate,rescanIntervalDays) VALUES (1,'Demo User','',0,'','18-24','Combination','Dark spots,Blackheads','Fragrance','${'$'}45/mo',45,'BOTH','2026-12-10',14)""",

        """INSERT INTO SkinScans (userId,date,imagePath,acne,redness,pigmentation,pores,healthScore,hydration,blackheads,comedones,whiteheads,darkSpotCount,texture,skinTypeDetected,summary,advice,isSample) VALUES (1,'2026-12-01',NULL,60,35,45,50,78,70,14,9,6,12,72,'Combination','Mild congestion around the nose and visible dark spots.','',1),(1,'2026-12-14',NULL,48,30,43,49,86,78,9,6,4,8,81,'Combination','Skin is improving. Dark spots and blackheads are lower.','Keep your routine and add a gentle moisturizer.',1)""",

        """INSERT INTO Products (userId,name,brand,category,ingredients,tag,usage,imagePath,source,status,compatibilityScore,compatibilitySummary,cautionNote,verdict,verdictReason,price,origin,whyRecommended) VALUES (1,'Clarifying Cleanser','Sample Brand','Cleanser','Salicylic Acid,Glycerin','Essential','AM / PM',NULL,'MANUAL','OWNED',0,'','','KEEP','Gentle daily cleanse that suits combination skin.',0,'',''),(1,'Night Renewal Serum','Sample Brand','Serum','Retinol','Caution','PM, 3x per week',NULL,'MANUAL','OWNED',0,'','','CAUTION','Retinol can irritate. Use it on alternate nights.',0,'',''),(1,'Exfoliating Toner','Sample Brand','Toner','Glycolic Acid','Caution','PM, 2x per week',NULL,'MANUAL','OWNED',0,'','','CAUTION','Do not use on the same night as retinol.',0,'',''),(1,'Daily Sunscreen','Sample Brand','Sunscreen','Zinc Oxide','Essential','AM',NULL,'MANUAL','OWNED',0,'','','KEEP','Protects dark spots from getting darker.',0,'',''),(1,'Niacinamide Serum 10%','Sample Brand','Serum','Niacinamide','Barrier-safe','AM / PM',NULL,'MANUAL','RECOMMENDED',0,'','','','',12,'LOCAL','Calms redness and helps fade dark spots.'),(1,'Hydrating Moisturizer','Sample Brand','Moisturizer','Hyaluronic Acid,Niacinamide','Barrier-safe','AM / PM',NULL,'SCAN','SCANNED',92,'Fits well with your morning routine.','Patch test first if your skin is sensitive.','','',0,'','')""",

        """INSERT INTO Ingredients (name,purpose,precautions,conflictsWith,isIrritant,normalizedName) VALUES ('Salicylic Acid','Unclogs pores','May cause dryness','Retinol,Glycolic Acid',1,'salicylic acid'),('Glycolic Acid','Exfoliates skin','Use sunscreen','Retinol,Salicylic Acid',1,'glycolic acid'),('Retinol','Helps acne and texture','Avoid in pregnancy','Salicylic Acid,Glycolic Acid,Benzoyl Peroxide',1,'retinol'),('Benzoyl Peroxide','Reduces acne bacteria','Can dry skin','Retinol',1,'benzoyl peroxide'),('Niacinamide','Supports skin barrier','Usually well tolerated','',0,'niacinamide'),('Hyaluronic Acid','Hydrates skin','Usually well tolerated','',0,'hyaluronic acid')""",

        """INSERT INTO Routines (userId,type,stepOrder,productName,reason,productId,category,frequency,instructions,time,days) VALUES (1,'MORNING',1,'Clarifying Cleanser','Removes excess oil',(SELECT id FROM Products WHERE userId=1 AND name='Clarifying Cleanser'),'Cleanser','Daily','Massage on wet skin for 60 seconds, then rinse.','08:00','DAILY'),(1,'MORNING',2,'Sunscreen','Protects against UV',(SELECT id FROM Products WHERE userId=1 AND name='Daily Sunscreen'),'Sunscreen','Daily','Apply two finger lengths as the last morning step.','08:05','DAILY'),(1,'NIGHT',1,'Clarifying Cleanser','Removes dirt',(SELECT id FROM Products WHERE userId=1 AND name='Clarifying Cleanser'),'Cleanser','Daily','Cleanse gently and pat dry.','21:00','DAILY'),(1,'NIGHT',2,'Night Renewal Serum','Targets acne',(SELECT id FROM Products WHERE userId=1 AND name='Night Renewal Serum'),'Serum','3x per week','Use a pea-sized amount on dry skin.','21:10','MON,WED,FRI')""",

        """INSERT INTO RoutineLogs (userId,routineId,date,completed,completedAt) VALUES (1,1,'2026-12-18',1,'8:02 AM'),(1,2,'2026-12-18',1,'8:06 AM'),(1,1,'2026-12-19',1,'8:05 AM'),(1,2,'2026-12-19',0,'')""",

        """INSERT INTO Reminders (userId,title,message,time,days,enabled) VALUES (1,'Evening routine','Time for your night routine.','21:00','DAILY',1)""",

        """INSERT INTO ChatHistory (userId,message,response,timestamp) VALUES (1,'Can I use retinol with glycolic acid?','Use them on alternate nights to avoid irritation.',1797206400000)"""
    )

    val upgradeStatements = listOf(
        // Users (only when still the untouched demo user)
        """UPDATE Users SET routineStartDate='2026-12-10' WHERE id=1 AND name='Demo User' AND routineStartDate=''""",
        """UPDATE Users SET concerns='Dark spots,Blackheads' WHERE id=1 AND name='Demo User' AND concerns='Acne,Pigmentation'""",
        """UPDATE Users SET budget='${'$'}45/mo' WHERE id=1 AND name='Demo User' AND budget='Medium'""",

        // Scans
        """UPDATE SkinScans SET healthScore=78,hydration=70,blackheads=14,comedones=9,whiteheads=6,darkSpotCount=12,texture=72,skinTypeDetected='Combination',summary='Mild congestion around the nose and visible dark spots.',advice='',isSample=1 WHERE userId=1 AND date='2026-12-01' AND healthScore=0""",
        """UPDATE SkinScans SET healthScore=86,hydration=78,blackheads=9,comedones=6,whiteheads=4,darkSpotCount=8,texture=81,skinTypeDetected='Combination',summary='Skin is improving. Dark spots and blackheads are lower.',advice='Keep your routine and add a gentle moisturizer.',isSample=1 WHERE userId=1 AND date='2026-12-14' AND healthScore=0""",

        // Products
        """UPDATE Products SET tag='Essential',usage='AM / PM',verdict='KEEP',verdictReason='Gentle daily cleanse that suits combination skin.' WHERE userId=1 AND name='Clarifying Cleanser' AND tag=''""",
        """UPDATE Products SET category='Serum',tag='Caution',usage='PM, 3x per week',verdict='CAUTION',verdictReason='Retinol can irritate. Use it on alternate nights.' WHERE userId=1 AND name='Night Renewal Serum' AND tag=''""",
        """UPDATE Products SET tag='Caution',usage='PM, 2x per week',verdict='CAUTION',verdictReason='Do not use on the same night as retinol.' WHERE userId=1 AND name='Exfoliating Toner' AND tag=''""",
        """INSERT INTO Products (userId,name,brand,category,ingredients,tag,usage,imagePath,source,status,compatibilityScore,compatibilitySummary,cautionNote,verdict,verdictReason,price,origin,whyRecommended) SELECT 1,'Daily Sunscreen','Sample Brand','Sunscreen','Zinc Oxide','Essential','AM',NULL,'MANUAL','OWNED',0,'','','KEEP','Protects dark spots from getting darker.',0,'','' WHERE EXISTS (SELECT 1 FROM Users WHERE id=1 AND name='Demo User')""",
        """INSERT INTO Products (userId,name,brand,category,ingredients,tag,usage,imagePath,source,status,compatibilityScore,compatibilitySummary,cautionNote,verdict,verdictReason,price,origin,whyRecommended) SELECT 1,'Niacinamide Serum 10%','Sample Brand','Serum','Niacinamide','Barrier-safe','AM / PM',NULL,'MANUAL','RECOMMENDED',0,'','','','',12,'LOCAL','Calms redness and helps fade dark spots.' WHERE EXISTS (SELECT 1 FROM Users WHERE id=1 AND name='Demo User')""",
        """INSERT INTO Products (userId,name,brand,category,ingredients,tag,usage,imagePath,source,status,compatibilityScore,compatibilitySummary,cautionNote,verdict,verdictReason,price,origin,whyRecommended) SELECT 1,'Hydrating Moisturizer','Sample Brand','Moisturizer','Hyaluronic Acid,Niacinamide','Barrier-safe','AM / PM',NULL,'SCAN','SCANNED',92,'Fits well with your morning routine.','Patch test first if your skin is sensitive.','','',0,'','' WHERE EXISTS (SELECT 1 FROM Users WHERE id=1 AND name='Demo User')""",

        // Ingredients
        """UPDATE Ingredients SET isIrritant=1 WHERE name IN ('Salicylic Acid','Glycolic Acid','Retinol','Benzoyl Peroxide')""",

        // Routine steps
        """UPDATE Routines SET productId=(SELECT id FROM Products WHERE userId=1 AND name='Clarifying Cleanser'),category='Cleanser',instructions='Massage on wet skin for 60 seconds, then rinse.',time='08:00' WHERE userId=1 AND type='MORNING' AND stepOrder=1 AND productName='Clarifying Cleanser' AND category=''""",
        """UPDATE Routines SET productId=(SELECT id FROM Products WHERE userId=1 AND name='Daily Sunscreen'),category='Sunscreen',instructions='Apply two finger lengths as the last morning step.',time='08:05' WHERE userId=1 AND type='MORNING' AND stepOrder=2 AND productName='Sunscreen' AND category=''""",
        """UPDATE Routines SET productId=(SELECT id FROM Products WHERE userId=1 AND name='Clarifying Cleanser'),category='Cleanser',instructions='Cleanse gently and pat dry.',time='21:00' WHERE userId=1 AND type='NIGHT' AND stepOrder=1 AND productName='Clarifying Cleanser' AND category=''""",
        """UPDATE Routines SET productId=(SELECT id FROM Products WHERE userId=1 AND name='Night Renewal Serum'),category='Serum',frequency='3x per week',instructions='Use a pea-sized amount on dry skin.',time='21:10',days='MON,WED,FRI' WHERE userId=1 AND type='NIGHT' AND stepOrder=2 AND productName='Night Renewal Serum' AND category=''""",

        // Tick boxes and reminder
        """INSERT INTO RoutineLogs (userId,routineId,date,completed,completedAt) SELECT 1,r.id,'2026-12-18',1,'8:02 AM' FROM Routines r WHERE r.userId=1 AND r.type='MORNING' AND r.stepOrder=1 AND r.category='Cleanser'""",
        """INSERT INTO RoutineLogs (userId,routineId,date,completed,completedAt) SELECT 1,r.id,'2026-12-18',1,'8:06 AM' FROM Routines r WHERE r.userId=1 AND r.type='MORNING' AND r.stepOrder=2 AND r.category='Sunscreen'""",
        """INSERT INTO RoutineLogs (userId,routineId,date,completed,completedAt) SELECT 1,r.id,'2026-12-19',1,'8:05 AM' FROM Routines r WHERE r.userId=1 AND r.type='MORNING' AND r.stepOrder=1 AND r.category='Cleanser'""",
        """INSERT INTO RoutineLogs (userId,routineId,date,completed,completedAt) SELECT 1,r.id,'2026-12-19',0,'' FROM Routines r WHERE r.userId=1 AND r.type='MORNING' AND r.stepOrder=2 AND r.category='Sunscreen'""",
        """INSERT INTO Reminders (userId,title,message,time,days,enabled) SELECT 1,'Evening routine','Time for your night routine.','21:00','DAILY',1 WHERE EXISTS (SELECT 1 FROM Users WHERE id=1 AND name='Demo User')"""
    )
}
