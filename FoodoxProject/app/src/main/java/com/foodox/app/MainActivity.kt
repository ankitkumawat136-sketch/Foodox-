package com.foodox.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import java.util.concurrent.TimeUnit

private val Red = Color(0xFF9F000B)
private val Cream = Color(0xFFFFFBF8)
private val Ink = Color(0xFF242124)

data class Food(val id:String, val name:String, val description:String, val price:Int, val emoji:String, val category:String)
data class CartLine(val food:Food, val qty:Int)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseApp.initializeApp(this)
        FoodoxActivityHolder.activity = this
        setContent { FoodoxApp() }
    }
}

@Composable
fun FoodoxApp() {
    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }
    var page by remember { mutableStateOf(if (auth.currentUser == null) "Welcome" else "Home") }
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var cart by remember { mutableStateOf(listOf<CartLine>()) }
    var selectedCategory by remember { mutableStateOf("All") }
    var payment by remember { mutableStateOf("UPI") }
    var address by remember { mutableStateOf("") }
    var orderPlaced by remember { mutableStateOf(false) }
    val foods = remember {
        mutableStateListOf(
            Food("pizza","Cheese Pizza","Classic cheese, fresh herbs",199,"🍕","Pizza"),
            Food("burger","Burger","Crispy patty with fresh lettuce",129,"🍔","Burger"),
            Food("salad","Green Salad","Fresh seasonal vegetables",99,"🥗","Healthy"),
            Food("fries","French Fries","Golden crispy potato fries",89,"🍟","Snacks"),
            Food("pasta","Creamy Pasta","Creamy sauce and herbs",179,"🍝","Pasta"),
            Food("sandwich","Veg Sandwich","Grilled garden-fresh sandwich",119,"🥪","Snacks")
        )
    }
    // Load remote menu if a menu collection exists; local menu remains as a reliable demo fallback.
    LaunchedEffect(Unit) {
        db.collection("menu").get().addOnSuccessListener { snap ->
            if (!snap.isEmpty) {
                val remote = snap.documents.mapNotNull { d ->
                    val name=d.getString("name") ?: return@mapNotNull null
                    Food(d.id,name,d.getString("description") ?: "",(d.getLong("price") ?: 0L).toInt(),
                        d.getString("emoji") ?: "🍽️",d.getString("category") ?: "Other")
                }
                if (remote.isNotEmpty()) { foods.clear(); foods.addAll(remote) }
            }
        }
    }
    val total = cart.sumOf { it.food.price * it.qty }
    MaterialTheme(colorScheme = lightColorScheme(primary=Red, background=Cream, surface=Cream)) {
        Scaffold(
            containerColor = Cream,
            bottomBar = {
                if (page in listOf("Home","Cart","Orders","Offers","Profile")) {
                    NavigationBar(containerColor=Color.Black, contentColor=Color.White) {
                        listOf("Home","Orders","Offers","Cart","Profile").forEach { p ->
                            NavigationBarItem(selected=page==p, onClick={page=p},
                                icon={ Icon(when(p) {
                                    "Home"->Icons.Default.Home; "Orders"->Icons.Default.ReceiptLong
                                    "Offers"->Icons.Default.LocalOffer; "Cart"->Icons.Default.ShoppingCart
                                    else->Icons.Default.Person }, contentDescription=p) },
                                label={ Text(p, fontSize=10.sp) },
                                colors=NavigationBarItemDefaults.colors(selectedIconColor=Color.White,
                                    selectedTextColor=Color.White, indicatorColor=Red, unselectedIconColor=Color.LightGray,
                                    unselectedTextColor=Color.LightGray))
                        }
                    }
                }
            }
        ) { pad ->
            Column(Modifier.fillMaxSize().padding(pad)) {
                when(page) {
                    "Welcome" -> WelcomeScreen({page="Login"})
                    "Login" -> LoginScreen(phone,{phone=it},message,{message=it},{
                        if (phone.length !in 10..13) message="Enter a valid phone number with country code"
                        else {
                            val number=if(phone.startsWith("+")) phone else "+91$phone"
                            val options=PhoneAuthOptions.newBuilder(auth).setPhoneNumber(number)
                                .setTimeout(60L,TimeUnit.SECONDS).setActivity(FoodoxActivityHolder.activity!!)
                                .setCallbacks(object: PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                                    override fun onVerificationCompleted(credential: com.google.firebase.auth.PhoneAuthCredential) {
                                        auth.signInWithCredential(credential).addOnSuccessListener { page="Home" }
                                    }
                                    override fun onVerificationFailed(e: com.google.firebase.FirebaseException) { message=e.localizedMessage ?: "OTP failed" }
                                    override fun onCodeSent(id:String, token:PhoneAuthProvider.ForceResendingToken) {
                                        verificationId=id; page="OTP"; message="OTP sent"
                                    }
                                }).build()
                            PhoneAuthProvider.verifyPhoneNumber(options)
                        }
                    })
                    "OTP" -> OtpScreen(otp,{otp=it},message,{
                        val id=verificationId
                        if(id==null) message="Request OTP again" else {
                            val credential=PhoneAuthProvider.getCredential(id,otp)
                            auth.signInWithCredential(credential).addOnSuccessListener { page="Home" }
                                .addOnFailureListener { message=it.localizedMessage ?: "Invalid OTP" }
                        }
                    })
                    "Home" -> HomeScreen(foods,selectedCategory,{selectedCategory=it},{ f ->
                        val old=cart.find { it.food.id==f.id }
                        cart=if(old==null) cart+CartLine(f,1) else cart.map { if(it.food.id==f.id) it.copy(qty=it.qty+1) else it }
                        message="${f.name} added to cart"
                    },message)
                    "Cart" -> CartScreen(cart,{line,delta ->
                        cart=cart.mapNotNull { if(it.food.id==line.food.id) {
                            val q=it.qty+delta; if(q<=0) null else it.copy(qty=q)
                        } else it }
                    },total,{page="Checkout"})
                    "Checkout" -> CheckoutScreen(address,{address=it},payment,{payment=it},total,cart.isNotEmpty(),{
                        if(address.isBlank()) message="Please enter delivery address"
                        else {
                            val order=hashMapOf("uid" to (auth.currentUser?.uid ?: "guest"),
                                "items" to cart.map { mapOf("foodId" to it.food.id,"name" to it.food.name,"qty" to it.qty,"price" to it.food.price) },
                                "total" to total,"address" to address,"paymentMethod" to payment,
                                "status" to "Placed","createdAt" to System.currentTimeMillis())
                            db.collection("orders").add(order).addOnSuccessListener {
                                cart=emptyList(); orderPlaced=true; page="OrderSuccess"
                            }.addOnFailureListener { message="Order save failed: ${it.localizedMessage}" }
                        }
                    },message)
                    "OrderSuccess" -> InfoScreen("Order placed!","Your Foodox order has been placed successfully.", "Continue shopping") { page="Home" }
                    "Orders" -> OrdersScreen(db,auth.currentUser?.uid)
                    "Offers" -> OffersScreen()
                    "Profile" -> ProfileScreen(auth.currentUser?.phoneNumber ?: "Guest", {page="Addresses"},{page="Payment Methods"},{page="About Us"},{page="Terms & Conditions"},{auth.signOut();page="Welcome"})
                    "Addresses" -> AddressScreen(address,{address=it},{page="Profile"})
                    "Payment Methods" -> PaymentMethodsScreen(payment,{payment=it},{page="Profile"})
                    "About Us" -> InfoScreen("About Foodox","Foodox helps you discover delicious food and order it with a simple, friendly experience.","Back") { page="Profile" }
                    "Terms & Conditions" -> InfoScreen("Terms & Conditions","Orders are subject to restaurant availability. Prices and delivery estimates may change. Refunds and cancellations are handled according to the applicable order policy.","Back") { page="Profile" }
                    else -> InfoScreen(page,"Coming soon","Back") { page="Profile" }
                }
            }
        }
    }
}

private object FoodoxActivityHolder { var activity: ComponentActivity? = null }

@Composable fun BrandHeader() {
    Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment=Alignment.CenterHorizontally) {
        Text("🍲",fontSize=42.sp)
        Text("FOODOX",fontSize=28.sp,fontWeight=FontWeight.Black,color=Red)
        Text("Food Delivery",fontSize=12.sp,color=Ink)
    }
}
@Composable fun RedButton(text:String,onClick:()->Unit,enabled:Boolean=true) {
    Button(onClick=onClick,enabled=enabled,modifier=Modifier.fillMaxWidth().height(48.dp),
        shape=RoundedCornerShape(24.dp),colors=ButtonDefaults.buttonColors(containerColor=Red)) {
        Text(text,fontWeight=FontWeight.Bold)
    }
}
@Composable fun WelcomeScreen(go:()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        BrandHeader()
        Text("Five Together Strong",fontSize=27.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,color=Ink)
        Text("Express Eats & Food On Time",color=Color.Gray,modifier=Modifier.padding(10.dp))
        Text("👨🏻‍🍳",fontSize=100.sp)
        Spacer(Modifier.height(20.dp)); RedButton("GET STARTED",go)
    }
}
@Composable fun LoginScreen(phone:String,onPhone:(String)->Unit,msg:String,onMsg:(String)->Unit,send:()->Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        BrandHeader(); Text("One final step still stands ahead",fontSize=22.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
        Text("Enter your mobile number",color=Color.Gray)
        OutlinedTextField(phone,onPhone,label={Text("Mobile number")},placeholder={Text("9876543210")},modifier=Modifier.fillMaxWidth())
        if(msg.isNotBlank()) Text(msg,color=Red)
        RedButton("Continue with phone",send)
        Text("OTP verification is handled by Firebase Phone Authentication.",fontSize=11.sp,color=Color.Gray,modifier=Modifier.padding(12.dp))
    }
}
@Composable fun OtpScreen(otp:String,onOtp:(String)->Unit,msg:String,verify:()->Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
        BrandHeader(); Text("Verify your mobile number",fontSize=22.sp,fontWeight=FontWeight.Bold)
        OutlinedTextField(otp,onOtp,label={Text("6-digit OTP")})
        Text(msg,color=Red); RedButton("Verify OTP",verify)
    }
}
@Composable fun HomeScreen(foods:List<Food>,category:String,onCategory:(String)->Unit,add:(Food)->Unit,msg:String) {
    val categories=listOf("All","Pizza","Burger","Healthy","Snacks","Pasta")
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            Column { Text("Hello, Food Lover!",fontSize=13.sp,color=Color.Gray); Text("Get Your Favorite\nDinner Delivered Fresh",fontSize=22.sp,fontWeight=FontWeight.Bold,color=Ink) }
            Text("🍲",fontSize=35.sp)
        }
        OutlinedTextField("",{},modifier=Modifier.fillMaxWidth().padding(vertical=10.dp),placeholder={Text("Search for restaurants or food")},leadingIcon={Icon(Icons.Default.Search,null)})
        Text("Hot & Delicious Food Delivered To You",fontWeight=FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            categories.forEach { FilterChip(selected=category==it,onClick={onCategory(it)},label={Text(it)}) }
        }
        if(msg.isNotBlank()) Text(msg,color=Red,fontSize=12.sp)
        LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(foods.filter { category=="All" || it.category==category }) { f ->
                Card(colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(f.emoji,fontSize=45.sp)
                        Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                            Text(f.name,fontWeight=FontWeight.Bold,fontSize=16.sp)
                            Text(f.description,fontSize=11.sp,color=Color.Gray)
                            Text("₹${f.price}",fontWeight=FontWeight.Bold,color=Red)
                        }
                        Button(onClick={add(f)},colors=ButtonDefaults.buttonColors(containerColor=Red)) { Text("ADD") }
                    }
                }
            }
        }
    }
}
@Composable fun CartScreen(cart:List<CartLine>,change:(CartLine,Int)->Unit,total:Int,checkout:()->Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text("Your Cart",fontSize=25.sp,fontWeight=FontWeight.Bold)
        if(cart.isEmpty()) Text("Your cart is empty. Add delicious food from Home.",modifier=Modifier.padding(20.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(cart) { l -> Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(l.food.emoji,fontSize=32.sp); Column(Modifier.weight(1f).padding(10.dp)) { Text(l.food.name,fontWeight=FontWeight.Bold); Text("₹${l.food.price}") }
                TextButton(onClick={change(l,-1)}) { Text("−") }; Text("${l.qty}"); TextButton(onClick={change(l,1)}) { Text("+") }
            } }
        }
        Text("Total: ₹$total",fontSize=20.sp,fontWeight=FontWeight.Bold)
        RedButton("Proceed to Checkout",checkout,cart.isNotEmpty())
    }
}
@Composable fun CheckoutScreen(address:String,onAddress:(String)->Unit,payment:String,onPayment:(String)->Unit,total:Int,hasItems:Boolean,place:()->Unit,msg:String) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Checkout",fontSize=25.sp,fontWeight=FontWeight.Bold)
        Text("Delivery Address",fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=18.dp))
        OutlinedTextField(address,onAddress,modifier=Modifier.fillMaxWidth(),label={Text("Full delivery address")},minLines=3)
        Text("Payment Method",fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=18.dp))
        listOf("UPI","Credit / Debit Card","Net Banking","Wallet","Cash On Delivery").forEach {
            Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(payment==it,{onPayment(it)}); Text(it) }
        }
        Text("Total Payable: ₹$total",fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(vertical=15.dp))
        if(msg.isNotBlank()) Text(msg,color=Red)
        RedButton("Place Order",place,hasItems)
        Text("Demo checkout: online payment methods are selections only; connect a payment gateway before accepting real payments.",fontSize=11.sp,color=Color.Gray,modifier=Modifier.padding(8.dp))
    }
}
@Composable fun OrdersScreen(db:FirebaseFirestore,uid:String?) {
    var rows by remember { mutableStateOf(listOf<String>()) }
    LaunchedEffect(uid) { if(uid!=null) db.collection("orders").whereEqualTo("uid",uid).get().addOnSuccessListener { s ->
        rows=s.documents.map { "Order ${it.id.takeLast(6)} • ₹${it.getLong("total") ?: 0} • ${it.getString("status") ?: "Placed"}" }
    } }
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text("My Order",fontSize=25.sp,fontWeight=FontWeight.Bold)
        if(rows.isEmpty()) Text("No orders found yet.",modifier=Modifier.padding(20.dp))
        rows.forEach { Text(it,modifier=Modifier.fillMaxWidth().padding(12.dp).background(Color.White,RoundedCornerShape(12.dp)).padding(16.dp)) }
    }
}
@Composable fun OffersScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Offer",fontSize=25.sp,fontWeight=FontWeight.Bold)
        listOf("FLAT 20% OFF — On your first order. Use Code FOOD20",
            "FLAT ₹100 OFF — On orders above ₹499. Use Code SAVE100",
            "FREE DELIVERY — On orders above ₹199").forEach { Card(Modifier.fillMaxWidth().padding(vertical=8.dp),colors=CardDefaults.cardColors(containerColor=Color.White)) {
            Column(Modifier.padding(18.dp)) { Text(it,fontWeight=FontWeight.Bold,color=Red); Text("T&C apply",fontSize=11.sp,color=Color.Gray) }
        } }
    }
}
@Composable fun ProfileScreen(phone:String,addresses:()->Unit,payments:()->Unit,about:()->Unit,terms:()->Unit,logout:()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Profile",fontSize=25.sp,fontWeight=FontWeight.Bold)
        Card(Modifier.fillMaxWidth().padding(vertical=12.dp),colors=CardDefaults.cardColors(containerColor=Color.White)) {
            Row(Modifier.padding(18.dp),verticalAlignment=Alignment.CenterVertically) { Text("👤",fontSize=35.sp); Column(Modifier.padding(start=12.dp)) { Text("Foodox User",fontWeight=FontWeight.Bold); Text(phone,color=Color.Gray) } }
        }
        listOf("Addresses" to addresses,"Payment Methods" to payments,"About Us" to about,"Terms & Conditions" to terms).forEach { (label,action) ->
            OutlinedButton(onClick=action,modifier=Modifier.fillMaxWidth().padding(vertical=4.dp)) { Text("$label  ›") }
        }
        OutlinedButton(onClick=logout,modifier=Modifier.fillMaxWidth()) { Text("Sign out") }
    }
}
@Composable fun AddressScreen(address:String,onAddress:(String)->Unit,back:()->Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) { Text("Delivery Address",fontSize=24.sp,fontWeight=FontWeight.Bold); OutlinedTextField(address,onAddress,modifier=Modifier.fillMaxWidth(),minLines=3,label={Text("Address")}); RedButton("Save",back) }
}
@Composable fun PaymentMethodsScreen(payment:String,onPayment:(String)->Unit,back:()->Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) { Text("Payment Methods",fontSize=24.sp,fontWeight=FontWeight.Bold); listOf("UPI","Credit / Debit Card","Net Banking","Wallet","Cash On Delivery").forEach { Row(verticalAlignment=Alignment.CenterVertically) { RadioButton(payment==it,{onPayment(it)}); Text(it) } }; RedButton("Save",back) }
}
@Composable fun InfoScreen(title:String,body:String,button:String,back:()->Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center) { BrandHeader(); Text(title,fontSize=24.sp,fontWeight=FontWeight.Bold); Text(body,color=Color.Gray,modifier=Modifier.padding(vertical=20.dp)); RedButton(button,back) }
}
