import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        System.out.print("$ ");
        Scanner sc = new Scanner(System.in);
        String command = sc.nextLine();
        System.out.println(command + ": command not found");
        while (true) { 
        System.out.print("$ ");
        String command2 = sc.nextLine();
        if(command2.equals("exit")){
            break;
        }
        else{
            System.out.println(command2 + ": command not found");
            }
        }
    }
}
