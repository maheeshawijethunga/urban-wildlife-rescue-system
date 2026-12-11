public final class Bird extends Animal { //Bird inherits from animal
    @Override //Marks this area as the bird version of the inherited method
    public AnimalCategory getCategory() {  //returns the animal's category
        return AnimalCategory.BIRD; //identifies the object as bird
    }
}