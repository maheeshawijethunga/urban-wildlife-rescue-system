import java.util.Objects;

public abstract class Animal {
    public abstract AnimalCategory getCategory();

    public static Animal of(AnimalCategory category) {
        return switch (Objects.requireNonNull(category, "Animal category is required.")) {
            case BIRD -> new Bird();
            case REPTILE -> new Reptile();
            case MAMMAL -> new Mammal();
        };
    }
}