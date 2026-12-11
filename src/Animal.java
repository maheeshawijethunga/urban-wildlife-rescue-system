import java.util.Objects; //Provides a check for missing objects

public abstract class Animal { //Defines what all subclasses have in common
    public abstract AnimalCategory getCategory(); //every subclass supplies it own category

    public static Animal of(AnimalCategory category) { // Creates the animal for the selected category
        Objects.requireNonNull(category, "Animal category must not be null"); //checks that a category was supplied
        return switch (category){  //choosing correct subclass
            case BIRD -> new Bird();
            case REPTILE -> new Reptile();
            case MAMMAL -> new Mammal();
        };
    }
}