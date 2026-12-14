package com.example.dermax.data

object SampleData {
    val statements = listOf(
        """INSERT INTO Users (id,name,ageGroup,skinType,concerns,budget,sensitivities) VALUES (1,'Demo User','18-24','Combination','Acne,Pigmentation','Medium','Fragrance')""",
        """INSERT INTO SkinScans (userId,date,imagePath,acne,redness,pigmentation,pores) VALUES (1,'2026-12-01',NULL,60,35,45,50),(1,'2026-12-14',NULL,48,30,43,49)""",
        """INSERT INTO Products (userId,name,brand,category,ingredients) VALUES (1,'Clarifying Cleanser','Sample Brand','Cleanser','Salicylic Acid,Glycerin'),(1,'Night Renewal Serum','Sample Brand','Treatment','Retinol'),(1,'Exfoliating Toner','Sample Brand','Toner','Glycolic Acid')""",
        """INSERT INTO Ingredients (name,purpose,precautions,conflictsWith) VALUES ('Salicylic Acid','Unclogs pores','May cause dryness','Retinol,Glycolic Acid'),('Glycolic Acid','Exfoliates skin','Use sunscreen','Retinol,Salicylic Acid'),('Retinol','Helps acne and texture','Avoid in pregnancy','Salicylic Acid,Glycolic Acid,Benzoyl Peroxide'),('Benzoyl Peroxide','Reduces acne bacteria','Can dry skin','Retinol'),('Niacinamide','Supports skin barrier','Usually well tolerated',''),('Hyaluronic Acid','Hydrates skin','Usually well tolerated','')""",
        """INSERT INTO Routines (userId,type,stepOrder,productName,reason) VALUES (1,'MORNING',1,'Clarifying Cleanser','Removes excess oil'),(1,'MORNING',2,'Sunscreen','Protects against UV'),(1,'NIGHT',1,'Clarifying Cleanser','Removes dirt'),(1,'NIGHT',2,'Night Renewal Serum','Targets acne')""",
        """INSERT INTO ChatHistory (userId,message,response,timestamp) VALUES (1,'Can I use retinol with glycolic acid?','Use them on alternate nights to avoid irritation.',1797206400000)"""
    )
}
