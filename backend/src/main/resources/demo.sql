insert into users(role,email,password_hash,lat,lng) select v.role,v.email,crypt('demo1234',gen_salt('bf')),v.lat,v.lng from (values
('RESTAURANT','spice@demo.tomato',28.6139,77.2090),('RESTAURANT','napoli@demo.tomato',28.6170,77.2120),('RESTAURANT','dragon@demo.tomato',28.6100,77.2060),
('RESTAURANT','green@demo.tomato',28.6190,77.2040),('RESTAURANT','burger@demo.tomato',28.6120,77.2150),('RESTAURANT','sweet@demo.tomato',28.6155,77.2075),
('CUSTOMER','customer@demo.tomato',28.6200,77.2150),('RIDER','rider1@demo.tomato',28.6150,77.2100),('RIDER','rider2@demo.tomato',28.6160,77.2110)) v(role,email,lat,lng) on conflict(email) do nothing
-- next
insert into riders(id,capacity) select id,2 from users where role='RIDER' and email like '%@demo.tomato' on conflict do nothing
-- next
insert into restaurant_profiles(user_id,name,cuisine,description,rating,eta_min) select u.id,v.name,v.cuisine,v.descr,v.rating,v.eta from (values
('spice@demo.tomato','Spice Route','North Indian','Slow-cooked curries and fresh tandoor breads',4.6,30),('napoli@demo.tomato','Napoli Slice','Italian','Wood-fired pizza and handmade pasta',4.5,35),
('dragon@demo.tomato','Dragon Bowl','Chinese','Noodles, dumplings and wok classics',4.3,28),('green@demo.tomato','Green Leaf','Healthy','Salads, bowls and cold-pressed juices',4.7,25),
('burger@demo.tomato','Burger Barn','Burgers','Smash burgers, fries and shakes',4.4,22),('sweet@demo.tomato','Sweet Tooth','Desserts','Cakes, brownies and ice cream',4.8,20)) v(email,name,cuisine,descr,rating,eta)
join users u on u.email=v.email on conflict do nothing
-- next
insert into menu_items(restaurant_id,name,description,price,category) select u.id,v.name,v.descr,v.price,v.cat from (values
('spice@demo.tomato','Butter Chicken','Creamy tomato gravy, tender chicken',280,'Mains'),('spice@demo.tomato','Paneer Tikka','Charred cottage cheese, mint chutney',240,'Starters'),
('spice@demo.tomato','Dal Makhani','Overnight black lentils',190,'Mains'),('spice@demo.tomato','Garlic Naan','Fresh from the tandoor',60,'Breads'),('spice@demo.tomato','Veg Biryani','Fragrant basmati, whole spices',220,'Rice'),
('napoli@demo.tomato','Margherita Pizza','Tomato, mozzarella, basil',320,'Pizza'),('napoli@demo.tomato','Pepperoni Pizza','Spicy salami, extra cheese',390,'Pizza'),
('napoli@demo.tomato','Penne Arrabbiata','Chilli tomato sauce',260,'Pasta'),('napoli@demo.tomato','Garlic Bread','Herb butter, toasted',120,'Sides'),('napoli@demo.tomato','Tiramisu','Espresso-soaked layers',180,'Dessert'),
('dragon@demo.tomato','Veg Hakka Noodles','Wok-tossed with vegetables',180,'Noodles'),('dragon@demo.tomato','Chicken Dumplings','Steamed, chilli oil',220,'Starters'),
('dragon@demo.tomato','Kung Pao Chicken','Peanuts and dried chilli',290,'Mains'),('dragon@demo.tomato','Veg Manchurian','Crisp balls in soy-garlic sauce',200,'Mains'),
('green@demo.tomato','Quinoa Power Bowl','Roasted veg, chickpeas, tahini',290,'Bowls'),('green@demo.tomato','Caesar Salad','Romaine, parmesan, croutons',240,'Salads'),
('green@demo.tomato','Avocado Toast','Sourdough, lime, chilli flakes',210,'Breakfast'),('green@demo.tomato','Green Detox Juice','Cold-pressed, no sugar',150,'Drinks'),
('burger@demo.tomato','Classic Smash Burger','Double patty, cheddar, pickles',250,'Burgers'),('burger@demo.tomato','Crispy Chicken Burger','Buttermilk fried, slaw',270,'Burgers'),
('burger@demo.tomato','Loaded Fries','Cheese sauce, jalapenos',160,'Sides'),('burger@demo.tomato','Chocolate Shake','Thick and cold',170,'Drinks'),
('sweet@demo.tomato','Chocolate Brownie','Warm, fudgy centre',140,'Cakes'),('sweet@demo.tomato','Red Velvet Slice','Cream cheese frosting',160,'Cakes'),
('sweet@demo.tomato','Vanilla Bean Ice Cream','Two generous scoops',120,'Ice cream'),('sweet@demo.tomato','Gulab Jamun','Six pieces, saffron syrup',110,'Indian')) v(email,name,descr,price,cat)
join users u on u.email=v.email where not exists(select 1 from menu_items m where m.restaurant_id=u.id and m.name=v.name)
-- next
insert into coupons(code,percent,min_order) values('WELCOME20',20,200),('FLAT10',10,100) on conflict do nothing
