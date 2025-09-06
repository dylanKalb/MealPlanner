package mealplanner;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.stream.*;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Scanner;
import java.sql.*;
import java.util.Map;
import java.util.HashMap;

public class Main {
  public enum Days {Monday, Tuesday, Wednesday, Thursday, Friday, Saturday, Sunday}
  public enum Categories {breakfast, lunch, dinner}
  public static void main(String[] args) throws SQLException {
      Scanner scanner = new Scanner(System.in);
      String todo = null;

      String DB_URL = "jdbc:postgresql:meals_db";
      String USER = "postgres";
      String PASS = "1111";

      Connection connection = DriverManager.getConnection(DB_URL, USER, PASS);
      connection.setAutoCommit(true);

      Statement statement = connection.createStatement(ResultSet.TYPE_SCROLL_INSENSITIVE, ResultSet.CONCUR_READ_ONLY);
      statement.executeUpdate("CREATE TABLE IF NOT EXISTS meals" +
              "(category VARCHAR(9)," +
              "meal VARCHAR(24)," +
              "meal_id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY)");
      statement.executeUpdate("CREATE TABLE IF NOT EXISTS ingredients" +
              "(ingredient VARCHAR(24)," +
              "ingredient_id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY," +
              "meal_id INT," +
              "CONSTRAINT fk_meal_id FOREIGN KEY (meal_id) REFERENCES meals(meal_id) ON DELETE CASCADE)");
      statement.executeUpdate("CREATE TABLE IF NOT EXISTS plan" +
              "(meal_option VARCHAR(24)," +
              "meal_category VARCHAR(24)," +
              "meal_id INT," +
              "CONSTRAINT fk_meal_id FOREIGN KEY (meal_id) REFERENCES meals(meal_id) ON DELETE CASCADE)");

      Statement meals_statement = connection.createStatement();
      Statement ingredients_statement = connection.createStatement();
      PreparedStatement save_statement = connection.prepareStatement("");

      do{
          System.out.println("What would you like to do (add, show, plan, list plan, save, exit)?");
          todo = scanner.nextLine();

          switch(todo){
              case "add":
                  String name = null;
                  String[] ingredients = null;

                  System.out.println("Which meal do you want to add (breakfast, lunch, dinner)?");
                  String category = Helper.validateCategory(scanner);

                  System.out.println("Input the meal's name:");
                  while(true){
                      name = scanner.nextLine();
                      if(name.matches("[A-Za-z\\s]*") && !name.isBlank()){
                          break;
                      }else{
                          System.out.println("Wrong format. Use letters only!");
                      }
                  }

                  System.out.println("Input the ingredients:");
                  while(true){
                      ingredients = scanner.nextLine().split(",");
                      boolean temp = true;
                      for(int i=0; i<ingredients.length; i++){
                          ingredients[i] = ingredients[i].trim();
                          if(!ingredients[i].matches("[A-Za-z\\s]*") || ingredients[i].isBlank()){
                              System.out.println("Wrong format. Use letters only!");
                              temp = false;
                          }
                      }
                      if(temp){break;}
                  }

                  ResultSet rs = statement.executeQuery(String.format("INSERT INTO meals (category, meal) VALUES ('%s','%s') RETURNING meal_id",category,name));
                  rs.next();
                  int id = rs.getInt("meal_id");
                  for(String ingredient : ingredients){
                      statement.executeUpdate(String.format("INSERT INTO ingredients (ingredient, meal_id) VALUES ('%s','%s')",ingredient,id));
                  }
                  System.out.println("The meal has been added!");
                  break;
              case "show":
                  System.out.println("Which category do you want to print (breakfast, lunch, dinner)?");
                  String showCategory = Helper.validateCategory(scanner);
                  ResultSet meals_rs = meals_statement.executeQuery(String.format("SELECT * FROM meals WHERE category = '%s'",showCategory));
                  if(meals_rs.next()){
                      System.out.printf("Category: %s\n",showCategory);
                      do{
                          System.out.println("Name: "+meals_rs.getString("meal")+"\nIngredients:");
                          ResultSet ingredients_rs = ingredients_statement.executeQuery(String.format("SELECT * FROM ingredients WHERE meal_id = '%s'",meals_rs.getInt("meal_id")));
                          while(ingredients_rs.next()){
                              System.out.println(ingredients_rs.getString("ingredient"));
                          }
                      }while(meals_rs.next());
                  }else{
                      System.out.println("No meals found.");
                  }
                  break;
              case "plan":
                  statement.executeUpdate("DELETE FROM plan");
                  for(Days day : Days.values()){
                      System.out.println(day);
                      for (Categories categoryIndex : Categories.values()){
                          ResultSet categoryMeals = statement.executeQuery(String.format("SELECT meal FROM meals WHERE category = '%s' ORDER BY meal",categoryIndex));
                          while(categoryMeals.next()){
                              System.out.println(categoryMeals.getString("meal"));
                          }
                          System.out.printf("Choose the %s for %s from the list above:\n",categoryIndex,day);
                          ResultSet chooseMeal;
                          while (true) {
                              chooseMeal = statement.executeQuery(String.format("SELECT meal FROM meals WHERE category = '%s' AND meal = '%s'",categoryIndex,scanner.nextLine()));
                              if (chooseMeal.next()){
                                  break;
                              }else{
                                  System.out.print("This meal doesn’t exist. Choose a meal from the list above.");
                              }
                          }
                          statement.executeUpdate(String.format("INSERT INTO plan (meal_option,meal_category,meal_id) SELECT '%s','%s',meal_id FROM meals WHERE meal = '%s'",day,categoryIndex,chooseMeal.getString("meal")));
                      }
                      System.out.printf("Yeah! We planned the meals for %s.\n\n",day);
                  }
                  Helper.listPlan(statement);
                  break;
              case "list plan":
                  Helper.listPlan(statement);
                  break;
              case "save":
                  save_statement = connection.prepareStatement("SELECT meal_option, meal_category, plan.meal_id, ingredient FROM plan LEFT JOIN ingredients ON plan.meal_id = ingredients.meal_id");
                  ResultSet plan_ingredients = save_statement.executeQuery();
                  if(plan_ingredients.next()){
                      Map<String, Integer> ingredient_count = new HashMap<>();
                      do{
                          if(ingredient_count.containsKey(plan_ingredients.getString("ingredient"))){
                              Integer count = ingredient_count.get(plan_ingredients.getString("ingredient"));
                              ingredient_count.replace(plan_ingredients.getString("ingredient"), count+1);
                          }else{
                              ingredient_count.put(plan_ingredients.getString("ingredient"),1);
                          }
                      }while(plan_ingredients.next());
                      System.out.println("Input a filename:");
                      try (PrintWriter writer = new PrintWriter(scanner.nextLine())) {
                          for(Map.Entry<String,Integer> ingredient : ingredient_count.entrySet()){
                              writer.printf("%s",ingredient.getKey());
                              if(ingredient.getValue()>1){
                                  writer.printf(" x%d\n",ingredient.getValue());
                              }else{
                                  writer.println();
                              }
                          }
                      } catch (IOException e) {
                          System.out.printf("An exception occurred %s", e.getMessage());
                      }
                      System.out.println("Saved!");
                  }else{
                      System.out.println("Unable to save. Plan your meals first.");
                  }
                  break;
              case "exit":
                  System.out.println("Bye!");
                  break;
              default:
                  todo = "incorrect category";
                  System.out.println(todo);
          }
      }
      while (!todo.equals("exit"));

      save_statement.close();
      statement.close();
      meals_statement.close();
      ingredients_statement.close();
      connection.close();
  }
}

class Helper{
    public static String validateCategory(Scanner scanner){
        String category = null;
        do{
            if(category != null){
                System.out.println("Wrong meal category! Choose from: breakfast, lunch, dinner.");
            }
            category = scanner.nextLine();
        }
        while(!category.equals("breakfast") && !category.equals("lunch") && !category.equals("dinner"));
        return category;
    }
    public static void listPlan(Statement statement) throws SQLException{
        ResultSet resultSet = statement.executeQuery("SELECT plan.meal_option,plan.meal_category,meals.meal FROM plan LEFT JOIN meals ON plan.meal_id = meals.meal_id");
        if(resultSet.next()){
            for(Main.Days day : Main.Days.values()) {
                System.out.println(day);
                for (Main.Categories category : Main.Categories.values()) {
                    do {
                        if (resultSet.getString("meal_option").equals(day.toString()) && resultSet.getString("meal_category").equals(category.toString())) {
                            System.out.printf("%s%s: %s\n",category.toString().substring(0,1).toUpperCase(),category.toString().substring(1),resultSet.getString("meal"));
                        }
                    }
                    while(resultSet.next());
                    resultSet.first();
                }
                System.out.println();
            }
        }else{
            System.out.println("Database does not contain any meal plans");
        }
    }
}