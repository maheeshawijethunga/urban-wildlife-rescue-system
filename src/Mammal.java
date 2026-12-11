public final class Mammal extends Animal { // mammals inherits from animal
    @Override
    public AnimalCategory getCategory() {
        return AnimalCategory.MAMMAL;
    }
}