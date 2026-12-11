import java.util.Locale; // Makes equipment names lowercase consistently

public record Equipment(String name) { // stores one equipment name and compares equipment by that name
    public Equipment {  // runs when  new Equipment is created
        name = Validation.listItem(name, "Equipment name").toLowerCase(Locale.ROOT);   //validates and normalizes the name
    }
}