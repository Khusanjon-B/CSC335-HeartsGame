module client { 
    requires javafx.controls;
    requires javafx.fxml;
    requires transitive javafx.graphics;
    requires transitive com.google.gson;

    exports com.green;
    exports com.green.controller;
    exports com.green.cards;


    opens com.green.controller to javafx.fxml;
    opens com.green to javafx.fxml;
    
}
